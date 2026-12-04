package pl.course.copilot.cases.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import pl.course.copilot.common.CaseStatus;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.Stage;
import pl.course.copilot.common.StageStatus;
import tools.jackson.databind.json.JsonMapper;

/** The sink as an observer: event shapes, no rethrow after a failed send, heartbeat comments. No model involved. */
class StageEventSinkTest {

	/** Records what would be written; can simulate a closed connection. */
	private static final class RecordingEmitter extends SseEmitter {

		final List<String> sent = new ArrayList<>();
		volatile boolean broken;
		volatile boolean completed;

		RecordingEmitter() {
			super(180_000L);
		}

		@Override
		public void send(SseEventBuilder builder) throws IOException {
			if (broken) {
				throw new IOException("Broken pipe");
			}
			StringBuilder sb = new StringBuilder();
			builder.build().forEach(d -> sb.append(d.getData()));
			synchronized (sent) {
				sent.add(sb.toString());
			}
		}

		@Override
		public void complete() {
			completed = true;
		}

		List<String> snapshot() {
			synchronized (sent) {
				return List.copyOf(sent);
			}
		}
	}

	private final JsonMapper mapper = JsonMapper.builder().build();
	private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();

	@AfterEach
	void stop() {
		scheduler.shutdownNow();
	}

	@Test
	void eventsCarryTheAdrShapes() {
		RecordingEmitter emitter = new RecordingEmitter();
		StageEventSink sink = new StageEventSink(emitter, mapper, null, Duration.ofSeconds(10));

		sink.caseCreated(7);
		sink.stage(Stage.JEV, StageStatus.STARTED, null);
		sink.stage(Stage.JEV, StageStatus.FAILED, "Etap Model decyzyjny nie powiódł się");
		sink.done(7, CaseStatus.FAILED, NextStep.NEEDS_REVIEW);

		String all = String.join("|", emitter.snapshot());
		assertThat(all).contains("event:case").contains("{\"caseId\":7}")
				.contains("{\"stage\":\"JEV\",\"status\":\"STARTED\",\"label\":\"Model decyzyjny\"}")
				.contains("\"message\":\"Etap Model decyzyjny nie powiódł się\"")
				.contains("{\"caseId\":7,\"status\":\"FAILED\",\"nextStep\":\"NEEDS_REVIEW\"}");
		assertThat(emitter.completed).isTrue();
	}

	@Test
	void aFailedSendDetachesTheSinkAndIsNeverRethrown() {
		RecordingEmitter emitter = new RecordingEmitter();
		StageEventSink sink = new StageEventSink(emitter, mapper, null, Duration.ofSeconds(10));
		emitter.broken = true;

		assertThatCode(() -> {
			sink.stage(Stage.IMAGE, StageStatus.STARTED, null);
			sink.stage(Stage.IMAGE, StageStatus.COMPLETED, null);
			sink.done(1, CaseStatus.AWAITING_DECISION, NextStep.READY);
			sink.complete();
		}).doesNotThrowAnyException();
		assertThat(sink.isDetached()).isTrue();
		assertThat(emitter.snapshot()).isEmpty();
	}

	@Test
	void aDetachedSinkWithoutClientDiscardsEverything() {
		StageEventSink sink = StageEventSink.detached();
		assertThatCode(() -> {
			sink.caseCreated(1);
			sink.stage(Stage.RULES, StageStatus.COMPLETED, null);
			sink.done(1, CaseStatus.FAILED, null);
		}).doesNotThrowAnyException();
		assertThat(sink.isDetached()).isTrue();
	}

	@Test
	void heartbeatCommentsAreSentWhileOpenAndStopAfterDetach() throws Exception {
		RecordingEmitter emitter = new RecordingEmitter();
		StageEventSink sink = new StageEventSink(emitter, mapper, scheduler, Duration.ofMillis(50));

		Thread.sleep(400);
		assertThat(emitter.snapshot()).isNotEmpty().allSatisfy(s -> assertThat(s).contains("heartbeat"));

		emitter.broken = true;
		Thread.sleep(200);
		assertThat(sink.isDetached()).isTrue();
		sink.complete();
	}

	@Test
	void nothingIsSentAfterDone() {
		RecordingEmitter emitter = new RecordingEmitter();
		StageEventSink sink = new StageEventSink(emitter, mapper, null, Duration.ofSeconds(10));
		sink.done(1, CaseStatus.AWAITING_DECISION, NextStep.READY);
		int count = emitter.snapshot().size();
		sink.stage(Stage.AGENT, StageStatus.COMPLETED, null);
		sink.error("INTERNAL", "x");
		assertThat(emitter.snapshot()).hasSize(count);
	}
}
