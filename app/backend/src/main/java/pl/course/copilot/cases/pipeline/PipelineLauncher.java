package pl.course.copilot.cases.pipeline;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import pl.course.copilot.cases.persistence.CaseRepository;
import pl.course.copilot.common.CaseStatus;
import pl.course.copilot.common.ErrorCode;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.Stage;

/**
 * Starts a pipeline run on the virtual-thread task executor, detached from the HTTP request (ADR-001 D-001-1). The
 * caller must hold the {@link CaseRunGuard} slot of the case; it is released here when the run ends.
 */
@Component
public class PipelineLauncher {

	static final String UNEXPECTED = "Wystąpił nieoczekiwany błąd";
	private static final Logger log = LoggerFactory.getLogger(PipelineLauncher.class);

	private final CasePipeline pipeline;
	private final CaseRunGuard guard;
	private final CaseRepository cases;
	private final StageEventSinkFactory sinks;
	private final AsyncTaskExecutor executor;

	public PipelineLauncher(CasePipeline pipeline, CaseRunGuard guard, CaseRepository cases,
			StageEventSinkFactory sinks, @Qualifier("applicationTaskExecutor") AsyncTaskExecutor executor) {
		this.pipeline = pipeline;
		this.guard = guard;
		this.cases = cases;
		this.sinks = sinks;
		this.executor = executor;
	}

	/** Returns immediately; {@code sendCase} adds the {@code case} event as the first one (submit only). */
	public void launch(long caseId, Stage from, SseEmitter emitter, boolean sendCase) {
		StageEventSink sink = sinks.create(emitter);
		try {
			executor.execute(() -> runTask(caseId, from, sink, sendCase));
		}
		catch (RuntimeException e) {
			log.error("Case {}: the pipeline could not be started", caseId, e);
			guard.release(caseId);
			failUnfinished(caseId, from);
			sink.error(ErrorCode.INTERNAL.code(), UNEXPECTED);
		}
	}

	private void runTask(long caseId, Stage from, StageEventSink sink, boolean sendCase) {
		try {
			if (sendCase) {
				sink.caseCreated(caseId);
			}
			pipeline.run(caseId, from, sink);
		}
		catch (Throwable t) {
			log.error("Case {}: the pipeline stopped unexpectedly", caseId, t);
			failUnfinished(caseId, from);
			sink.error(ErrorCode.INTERNAL.code(), UNEXPECTED);
		}
		finally {
			sink.complete();
			guard.release(caseId);
		}
	}

	/** A case must never stay PROCESSING after a crash of the run: it becomes FAILED, ready for a retry. */
	private void failUnfinished(long caseId, Stage from) {
		try {
			cases.find(caseId).filter(c -> c.status() == CaseStatus.PROCESSING).ifPresent(c -> {
				cases.setNextStep(caseId, NextStep.NEEDS_REVIEW);
				cases.setStatus(caseId, CaseStatus.FAILED, from);
			});
		}
		catch (RuntimeException e) {
			log.error("Case {}: could not mark it FAILED", caseId, e);
		}
	}
}
