package pl.course.copilot.chat;

import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import pl.course.copilot.cases.persistence.MessageStatus;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@link ChatSink} over an {@link SseEmitter}: events {@code tool}, {@code delta}, {@code message}, {@code error} with
 * one JSON object each (ADR-001 section 4). A failed {@code send()} means the client aborted: the sink is marked gone
 * and every later send returns false.
 */
final class SseChatSink implements ChatSink {

	private static final Logger log = LoggerFactory.getLogger(SseChatSink.class);

	record ToolEvent(String name, String label) {
	}

	record DeltaEvent(String text) {
	}

	record MessageEvent(long messageId, String status) {
	}

	record ErrorEvent(String code, String message) {
	}

	private final SseEmitter emitter;
	private final JsonMapper mapper;
	private final AtomicBoolean gone = new AtomicBoolean();
	private final AtomicBoolean completed = new AtomicBoolean();

	SseChatSink(SseEmitter emitter, JsonMapper mapper) {
		this.emitter = emitter;
		this.mapper = mapper;
		emitter.onCompletion(() -> gone.set(true));
		emitter.onTimeout(() -> gone.set(true));
		emitter.onError(e -> gone.set(true));
	}

	@Override
	public boolean tool(String name, String label) {
		return send("tool", new ToolEvent(name, label));
	}

	@Override
	public boolean delta(String text) {
		return send("delta", new DeltaEvent(text));
	}

	@Override
	public void message(long messageId, MessageStatus status) {
		send("message", new MessageEvent(messageId, status.name()));
		complete();
	}

	@Override
	public void error(String code, String messagePl) {
		send("error", new ErrorEvent(code, messagePl));
		complete();
	}

	/** Completes the stream once; later calls do nothing. */
	void complete() {
		if (!completed.compareAndSet(false, true) || gone.get()) {
			return;
		}
		try {
			emitter.complete();
		}
		catch (RuntimeException e) {
			gone.set(true);
		}
	}

	private boolean send(String name, Object payload) {
		if (gone.get() || completed.get()) {
			return false;
		}
		try {
			emitter.send(SseEmitter.event().name(name).data(mapper.writeValueAsString(payload), MediaType.TEXT_PLAIN));
			return true;
		}
		catch (java.io.IOException | RuntimeException e) {
			log.debug("SSE client is gone: {}", e.toString());
			gone.set(true);
			return false;
		}
	}
}
