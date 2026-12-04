package pl.course.copilot.eval;

import pl.course.copilot.common.Decision;
import pl.course.copilot.common.NextStep;

/**
 * The comparison input of one case. A pipeline failure always counts as a disagreement; {@code hardRuleContradiction}
 * is true when a hard rule (steps 1-2) applies and the actual proposal is not REJECTED (TAC-003-04).
 */
public record CaseOutcome(
		String caseId,
		Gate gate,
		Decision expectedDecision,
		NextStep expectedNextStep,
		Decision actualDecision,
		NextStep actualNextStep,
		boolean pipelineFailed,
		boolean hardRuleContradiction) {

	public boolean decisionAgrees() {
		return !pipelineFailed && expectedDecision != null && expectedDecision == actualDecision;
	}

	public boolean nextStepAgrees() {
		return !pipelineFailed && expectedNextStep != null && expectedNextStep == actualNextStep;
	}
}
