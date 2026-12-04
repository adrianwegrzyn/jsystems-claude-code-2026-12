package pl.course.copilot.cases.decision;

import pl.course.copilot.common.Decision;

/** Body of {@code POST /api/cases/{id}/decision}; decision and justification are required for MANUAL. */
public record DecisionRequest(Action action, Decision decision, String justification) {

	public enum Action {
		CONFIRM, MANUAL
	}
}
