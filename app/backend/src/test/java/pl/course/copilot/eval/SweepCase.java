package pl.course.copilot.eval;

import pl.course.copilot.common.Decision;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.decision.PrecedenceInput;

/**
 * What the sweep needs per case: the expected values and the run's own precedence input (rules, judgments, image,
 * injection flag, failure flag), plus the agent reading of step 8 so that next steps replay faithfully.
 */
public record SweepCase(
		String caseId,
		Gate gate,
		Decision expectedDecision,
		NextStep expectedNextStep,
		PrecedenceInput input,
		boolean agentAgrees,
		boolean agentInjectionSuspected) {
}
