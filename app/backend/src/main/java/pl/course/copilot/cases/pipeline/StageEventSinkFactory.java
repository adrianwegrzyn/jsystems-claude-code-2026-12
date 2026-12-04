package pl.course.copilot.cases.pipeline;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import jakarta.annotation.PreDestroy;
import tools.jackson.databind.json.JsonMapper;

/** Creates sinks that share one daemon scheduler for the 10 s heartbeats. */
@Component
public class StageEventSinkFactory {

	private final JsonMapper mapper;
	private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "sse-heartbeat");
		t.setDaemon(true);
		return t;
	});

	public StageEventSinkFactory(JsonMapper mapper) {
		this.mapper = mapper;
	}

	public StageEventSink create(SseEmitter emitter) {
		return new StageEventSink(emitter, mapper, scheduler, StageEventSink.HEARTBEAT);
	}

	@PreDestroy
	void shutdown() {
		scheduler.shutdownNow();
	}
}
