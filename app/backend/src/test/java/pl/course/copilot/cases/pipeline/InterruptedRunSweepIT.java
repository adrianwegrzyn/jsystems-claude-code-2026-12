package pl.course.copilot.cases.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import pl.course.copilot.cases.persistence.CaseItSupport;
import pl.course.copilot.cases.persistence.CaseRecord;
import pl.course.copilot.cases.persistence.StageRunRecord;
import pl.course.copilot.cases.persistence.StageRunRepository;
import pl.course.copilot.cases.persistence.StageRunResult;
import pl.course.copilot.common.CaseStatus;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.Stage;
import pl.course.copilot.common.StageStatus;

/**
 * A case left {@code PROCESSING} by a stopped JVM must become retryable (plan A-22): at startup it is marked
 * {@code FAILED} with *Wymaga weryfikacji* at its first unfinished stage, and the interrupted stage run is closed.
 */
class InterruptedRunSweepIT extends CaseItSupport {

	@Autowired
	StageRunRepository stageRuns;

	private void completed(long caseId, Stage stage) {
		int attempt = stageRuns.start(caseId, stage);
		stageRuns.finish(caseId, stage, attempt,
				new StageRunResult(StageStatus.COMPLETED, null, 5L, null, null, null, null, null, null, null));
	}

	@Test
	void processingCaseBecomesFailedAtItsInterruptedStage() {
		long stuck = caseIn(CaseStatus.PROCESSING, NextStep.READY, Decision.ACCEPTED);
		completed(stuck, Stage.IMAGE);
		completed(stuck, Stage.RULES);
		stageRuns.start(stuck, Stage.JEV);
		long untouched = caseIn(CaseStatus.AWAITING_DECISION, NextStep.READY, Decision.ACCEPTED);

		int swept = new InterruptedRunSweep(cases, stageRuns).sweep();

		assertThat(swept).isEqualTo(1);
		CaseRecord c = cases.find(stuck).orElseThrow();
		assertThat(c.status()).isEqualTo(CaseStatus.FAILED);
		assertThat(c.failedStage()).isEqualTo(Stage.JEV);
		assertThat(c.nextStep()).isEqualTo(NextStep.NEEDS_REVIEW);
		List<StageRunRecord> latest = stageRuns.latestAttempts(stuck);
		assertThat(latest).filteredOn(r -> r.stage() == Stage.JEV).singleElement().satisfies(r -> {
			assertThat(r.status()).isEqualTo(StageStatus.FAILED);
			assertThat(r.errorCode()).isEqualTo("INTERNAL");
			assertThat(r.errorMessage()).isEqualTo(InterruptedRunSweep.INTERRUPTED);
		});
		assertThat(cases.find(untouched).orElseThrow().status()).isEqualTo(CaseStatus.AWAITING_DECISION);
	}

	@Test
	void processingCaseWithoutStageRunsFailsAtImage() {
		long stuck = caseIn(CaseStatus.PROCESSING, NextStep.READY, Decision.ACCEPTED);

		new InterruptedRunSweep(cases, stageRuns).sweep();

		CaseRecord c = cases.find(stuck).orElseThrow();
		assertThat(c.status()).isEqualTo(CaseStatus.FAILED);
		assertThat(c.failedStage()).isEqualTo(Stage.IMAGE);
	}
}
