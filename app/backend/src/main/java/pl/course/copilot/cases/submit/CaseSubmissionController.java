package pl.course.copilot.cases.submit;

import java.util.List;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import pl.course.copilot.cases.persistence.CaseRepository;
import pl.course.copilot.cases.pipeline.CaseRunGuard;
import pl.course.copilot.cases.pipeline.PipelineLauncher;
import pl.course.copilot.common.Stage;

/**
 * {@code POST /api/cases} (multipart, then text/event-stream), ADR-001 section 3.4: validate synchronously, save the
 * case with its reduced image, return the stream and run the pipeline on its own virtual thread.
 */
@RestController
public class CaseSubmissionController {

	static final long EMITTER_TIMEOUT_MS = 180_000L;

	private final SubmissionIntake intake;
	private final CaseRepository cases;
	private final CaseRunGuard guard;
	private final PipelineLauncher launcher;

	public CaseSubmissionController(SubmissionIntake intake, CaseRepository cases, CaseRunGuard guard,
			PipelineLauncher launcher) {
		this.intake = intake;
		this.cases = cases;
		this.guard = guard;
		this.launcher = launcher;
	}

	@PostMapping("/api/cases")
	public SseEmitter submit(@RequestPart(name = "case", required = false) String casePart,
			@RequestPart(name = "image", required = false) List<MultipartFile> image) {
		// the image bytes are read and normalised here, so the pipeline never depends on multipart cleanup
		SubmissionIntake.Accepted accepted = intake.accept(casePart, image);
		long caseId = cases.insert(accepted.newCase(), accepted.image());
		guard.tryAcquire(caseId);
		SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);
		launcher.launch(caseId, Stage.IMAGE, emitter, true);
		return emitter;
	}
}
