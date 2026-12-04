package pl.course.copilot.cases.pipeline;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.fasterxml.jackson.annotation.JsonInclude;

import pl.course.copilot.common.CaseStatus;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.Stage;
import pl.course.copilot.common.StageStatus;
import tools.jackson.databind.json.JsonMapper;

/**
 * Observer of a pipeline run over an {@link SseEmitter} (ADR-001 section 3.2 and D-001-1). A failed {@code send()}
 * marks the sink detached and is never rethrown: the pipeline goes on without a client. While the stream is open a
 * comment is sent every 10 s so that a disconnect is noticed. {@link #detached()} gives a sink without a client.
 */
public class StageEventSink {

	static final Duration HEARTBEAT = Duration.ofSeconds(10);
	private static final Logger log = LoggerFactory.getLogger(StageEventSink.class);

	record CaseEvent(long caseId) {
	}

	@JsonInclude(JsonInclude.Include.NON_NULL)
	record StageEvent(String stage, String status, String label, String message) {
	}

	record DoneEvent(long caseId, String status, String nextStep) {
	}

	record ErrorEvent(String code, String message) {
	}

	private final SseEmitter emitter;
	private final JsonMapper mapper;
	private final AtomicBoolean detached = new AtomicBoolean();
	private final AtomicBoolean completed = new AtomicBoolean();
	private volatile ScheduledFuture<?> heartbeat;

	/** A sink with a heartbeat every {@code interval}; {@code scheduler} may be null (no heartbeat). */
	public StageEventSink(SseEmitter emitter, JsonMapper mapper, ScheduledExecutorService scheduler,
			Duration interval) {
		this.emitter = emitter;
		this.mapper = mapper;
		if (emitter != null) {
			emitter.onCompletion(this::markDetached);
			emitter.onTimeout(this::markDetached);
			emitter.onError(e -> markDetached());
			if (scheduler != null) {
				this.heartbeat = scheduler.scheduleWithFixedDelay(this::heartbeat, interval.toMillis(),
						interval.toMillis(), TimeUnit.MILLISECONDS);
			}
		}
	}

	/** A sink that discards everything (no client). */
	public static StageEventSink detached() {
		return new StageEventSink(null, null, null, HEARTBEAT);
	}

	public boolean isDetached() {
		return emitter == null || detached.get();
	}

	public void caseCreated(long caseId) {
		send("case", new CaseEvent(caseId));
	}

	public void stage(Stage stage, StageStatus status, String message) {
		send("stage", new StageEvent(stage.code(), status.code(), stage.labelPl(), message));
	}

	public void done(long caseId, CaseStatus status, NextStep nextStep) {
		send("done", new DoneEvent(caseId, status.code(), nextStep == null ? null : nextStep.code()));
		complete();
	}

	public void error(String code, String messagePl) {
		send("error", new ErrorEvent(code, messagePl));
		complete();
	}

	/** Completes the stream once; later calls do nothing. */
	public void complete() {
		if (!completed.compareAndSet(false, true)) {
			return;
		}
		cancelHeartbeat();
		if (emitter != null && !detached.get()) {
			try {
				emitter.complete();
			}
			catch (RuntimeException e) {
				markDetached();
			}
		}
	}

	void heartbeat() {
		if (isDetached() || completed.get()) {
			cancelHeartbeat();
			return;
		}
		try {
			emitter.send(SseEmitter.event().comment("heartbeat"));
		}
		catch (IOException | RuntimeException e) {
			markDetached();
		}
	}

	private void send(String name, Object payload) {
		if (isDetached() || completed.get()) {
			return;
		}
		try {
			emitter.send(SseEmitter.event().name(name).data(mapper.writeValueAsString(payload), MediaType.TEXT_PLAIN));
		}
		catch (IOException | RuntimeException e) {
			log.debug("SSE client is gone, continuing without it: {}", e.toString());
			markDetached();
		}
	}

	private void markDetached() {
		detached.set(true);
		cancelHeartbeat();
	}

	private void cancelHeartbeat() {
		ScheduledFuture<?> h = heartbeat;
		if (h != null) {
			h.cancel(false);
		}
	}
}
