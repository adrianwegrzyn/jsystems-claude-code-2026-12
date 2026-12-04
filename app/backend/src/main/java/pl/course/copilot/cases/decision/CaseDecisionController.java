package pl.course.copilot.cases.decision;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import pl.course.copilot.cases.view.CaseView;

/** {@code POST /api/cases/{id}/decision}, ADR-001 section 5. */
@RestController
public class CaseDecisionController {

	private final FinalDecisionService service;

	public CaseDecisionController(FinalDecisionService service) {
		this.service = service;
	}

	@PostMapping("/api/cases/{id}/decision")
	public CaseView decide(@PathVariable long id, @RequestBody DecisionRequest request) {
		return service.decide(id, request);
	}
}
