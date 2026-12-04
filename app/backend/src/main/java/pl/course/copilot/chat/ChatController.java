package pl.course.copilot.chat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import pl.course.copilot.cases.persistence.CaseRecord;
import pl.course.copilot.cases.persistence.CaseRepository;
import pl.course.copilot.common.ApiException;
import pl.course.copilot.common.CaseStatus;
import pl.course.copilot.common.ErrorCode;
import pl.course.copilot.config.AppProperties;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@code POST /api/cases/{id}/messages} (JSON, then text/event-stream), ADR-001 section 5: validate synchronously, then
 * stream the reply from a virtual thread. Allowed in every status except {@code PROCESSING}, including {@code CLOSED}
 * (AC-41). One streaming reply per case at a time.
 */
@RestController
public class ChatController {

	static final String NOT_FOUND = "Nie znaleziono sprawy";
	static final String EMPTY = "Wiadomość nie może być pusta";
	static final String PROCESSING = "Sprawa jest w trakcie przetwarzania";
	static final String STREAMING = "Poczekaj na zakończenie odpowiedzi";
	static final String UNEXPECTED = "Wystąpił nieoczekiwany błąd";
	static final long EMITTER_TIMEOUT_MS = 120_000L;

	/** The request body. */
	public record ChatRequest(String content) {
	}

	private static final Logger log = LoggerFactory.getLogger(ChatController.class);

	private final CaseRepository cases;
	private final CaseChatService service;
	private final ChatRunGuard guard;
	private final AppProperties props;
	private final JsonMapper mapper;
	private final AsyncTaskExecutor executor;

	public ChatController(CaseRepository cases, CaseChatService service, ChatRunGuard guard, AppProperties props,
			JsonMapper mapper, @Qualifier("applicationTaskExecutor") AsyncTaskExecutor executor) {
		this.cases = cases;
		this.service = service;
		this.guard = guard;
		this.props = props;
		this.mapper = mapper;
		this.executor = executor;
	}

	@PostMapping("/api/cases/{id}/messages")
	public SseEmitter post(@PathVariable long id, @RequestBody(required = false) ChatRequest body) {
		CaseRecord c = cases.find(id)
				.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, NOT_FOUND));
		String content = body == null ? null : body.content();
		if (content == null || content.isBlank()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, EMPTY);
		}
		int max = props.limits().chatMessageMax();
		if (content.codePointCount(0, content.length()) > max) {
			throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED,
					"Wiadomość może mieć maksymalnie " + max + " znaków");
		}
		if (c.status() == CaseStatus.PROCESSING) {
			throw new ApiException(HttpStatus.CONFLICT, ErrorCode.CONFLICT, PROCESSING);
		}
		if (!guard.tryAcquire(id)) {
			throw new ApiException(HttpStatus.CONFLICT, ErrorCode.CONFLICT, STREAMING);
		}
		SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
		SseChatSink sink = new SseChatSink(emitter, mapper);
		try {
			executor.execute(() -> run(id, content, sink));
		}
		catch (RuntimeException e) {
			guard.release(id);
			log.error("Case {}: the chat reply could not be started", id, e);
			sink.error(ErrorCode.INTERNAL.code(), UNEXPECTED);
		}
		return emitter;
	}

	private void run(long id, String content, SseChatSink sink) {
		try {
			service.reply(id, content, sink);
		}
		catch (Throwable t) {
			log.error("Case {}: the chat reply stopped unexpectedly", id, t);
			sink.error(ErrorCode.INTERNAL.code(), UNEXPECTED);
		}
		finally {
			sink.complete();
			guard.release(id);
		}
	}
}
