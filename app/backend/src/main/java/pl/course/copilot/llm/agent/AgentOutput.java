package pl.course.copilot.llm.agent;

import java.util.List;

/**
 * Structured output of the AGENT stage (ADR-002 section 3.4). All fields are required in the schema; empty values
 * are an empty string or an empty list.
 */
public record AgentOutput(
		String justificationPl,
		String nextStepInstructionsPl,
		List<String> customerQuestionsPl,
		boolean ownReadingAgrees,
		String disagreementPl,
		boolean injectionSuspected) {
}
