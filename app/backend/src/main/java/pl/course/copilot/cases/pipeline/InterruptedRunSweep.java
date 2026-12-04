package pl.course.copilot.cases.pipeline;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import pl.course.copilot.cases.persistence.CaseRepository;
import pl.course.copilot.cases.persistence.StageRunRecord;
import pl.course.copilot.cases.persistence.StageRunRepository;
import pl.course.copilot.cases.persistence.StageRunResult;
import pl.course.copilot.common.CaseStatus;
import pl.course.copilot.common.ErrorCode;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.Stage;
import pl.course.copilot.common.StageStatus;

/**
 * At startup no pipeline runs yet, so every {@code PROCESSING} case was interrupted by a stopped JVM (plan A-22). It
 * becomes {@code FAILED} with *Wymaga weryfikacji* at its first unfinished stage, so *Spróbuj ponownie* works; the
 * interrupted stage run is closed as failed.
 */
@Component
public class InterruptedRunSweep implements ApplicationRunner {

	static final String INTERRUPTED = "Przetwarzanie przerwane przez ponowne uruchomienie aplikacji";
	private static final Logger log = LoggerFactory.getLogger(InterruptedRunSweep.class);

	private final CaseRepository cases;
	private final StageRunRepository stageRuns;

	public InterruptedRunSweep(CaseRepository cases, StageRunRepository stageRuns) {
		this.cases = cases;
		this.stageRuns = stageRuns;
	}

	@Override
	public void run(ApplicationArguments args) {
		int swept = sweep();
		if (swept > 0) {
			log.warn("{} interrupted case(s) marked FAILED for a retry", swept);
		}
	}

	/** @return the number of cases moved from PROCESSING to FAILED */
	public int sweep() {
		int swept = 0;
		for (long caseId : cases.findIdsByStatus(CaseStatus.PROCESSING)) {
			Map<Stage, StageRunRecord> latest = stageRuns.latestAttempts(caseId).stream()
					.collect(Collectors.toMap(StageRunRecord::stage, Function.identity()));
			Stage failed = Stage.IMAGE;
			for (Stage s : Stage.values()) {
				StageRunRecord r = latest.get(s);
				if (r == null || r.status() != StageStatus.COMPLETED) {
					failed = s;
					break;
				}
			}
			latest.values().stream().filter(r -> r.status() == StageStatus.STARTED)
					.forEach(r -> stageRuns.finish(caseId, r.stage(), r.attempt(), new StageRunResult(
							StageStatus.FAILED, null, null, null, ErrorCode.INTERNAL.code(), INTERRUPTED, null, null,
							null, null)));
			cases.setNextStep(caseId, NextStep.NEEDS_REVIEW);
			cases.setStatus(caseId, CaseStatus.FAILED, failed);
			swept++;
		}
		return swept;
	}
}
