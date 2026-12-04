package pl.course.copilot.llm.guard;

import java.util.List;

import pl.course.copilot.common.Decision;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.RuleResult;

/** Everything the first agent message needs; decision and conflict may be null. */
public record AssemblyInput(
		Decision decision,
		NextStep nextStep,
		List<RuleResult> basisRules,
		String justificationPl,
		String r6QuoteOrNull,
		Conflict conflictOrNull,
		boolean injectionDetected,
		String nextStepInstructionsPl,
		List<String> customerQuestionsPl) {
}
