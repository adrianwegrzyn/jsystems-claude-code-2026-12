package pl.course.copilot.cases.submit;

import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import pl.course.copilot.cases.persistence.CaseRecord;
import pl.course.copilot.cases.persistence.CaseRepository;
import pl.course.copilot.cases.persistence.StageRunRecord;
import pl.course.copilot.cases.persistence.StageRunRepository;
import pl.course.copilot.cases.pipeline.CaseRunGuard;
import pl.course.copilot.cases.pipeline.PipelineLauncher;
import pl.course.copilot.common.ApiException;
import pl.course.copilot.common.CaseStatus;
import pl.course.copilot.common.ErrorCode;
import pl.course.copilot.common.Stage;
import pl.course.copilot.common.StageStatus;

/** {@code POST /api/cases/{id}/retry}: reruns the earliest failed stage and every later one (ADR-001 section 3.4). */
@RestController
public class CaseRetryController {

	static final String NOT_FAILED = "Sprawa nie wymaga ponowienia";
	static final String PROCESSING = "Sprawa jest w trakcie przetwarzania";
	static final String NOT_FOUND = "Nie znaleziono sprawy";

	private final CaseRepository cases;
	private final StageRunRepository stageRuns;
	private final CaseRunGuard guard;
	private final PipelineLauncher launcher;

	public CaseRetryController(CaseRepository cases, StageRunRepository stageRuns, CaseRunGuard guard,
			PipelineLauncher launcher) {
		this.cases = cases;
		this.stageRuns = stageRuns;
		this.guard = guard;
		this.launcher = launcher;
	}

	@PostMapping("/api/cases/{id}/retry")
	public SseEmitter retry(@PathVariable long id) {
		if (cases.find(id).isEmpty()) {
			throw new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, NOT_FOUND);
		}
		// the in-memory guard first: a double click cannot pass the status check twice
		if (!guard.tryAcquire(id)) {
			throw new ApiException(HttpStatus.CONFLICT, ErrorCode.CONFLICT, PROCESSING);
		}
		boolean launched = false;
		try {
			CaseRecord c = cases.find(id).orElseThrow(
					() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, NOT_FOUND));
			if (c.status() == CaseStatus.PROCESSING) {
				throw new ApiException(HttpStatus.CONFLICT, ErrorCode.CONFLICT, PROCESSING);
			}
			if (c.status() != CaseStatus.FAILED) {
				throw new ApiException(HttpStatus.CONFLICT, ErrorCode.CONFLICT, NOT_FAILED);
			}
			Stage from = earliestUnfinished(id, c.failedStage());
			cases.setStatus(id, CaseStatus.PROCESSING, null);
			SseEmitter emitter = new SseEmitter(CaseSubmissionController.EMITTER_TIMEOUT_MS);
			launcher.launch(id, from, emitter, false);
			launched = true;
			return emitter;
		}
		finally {
			if (!launched) {
				guard.release(id);
			}
		}
	}

	/** The first stage whose latest attempt is missing or not completed; the stored failed stage as the fallback. */
	private Stage earliestUnfinished(long caseId, Stage storedFailed) {
		Map<Stage, StageRunRecord> latest = stageRuns.latestAttempts(caseId).stream()
				.collect(Collectors.toMap(StageRunRecord::stage, Function.identity()));
		for (Stage s : Stage.values()) {
			StageRunRecord r = latest.get(s);
			if (r == null || r.status() != StageStatus.COMPLETED) {
				return s;
			}
		}
		return storedFailed != null ? storedFailed : Stage.IMAGE;
	}
}
