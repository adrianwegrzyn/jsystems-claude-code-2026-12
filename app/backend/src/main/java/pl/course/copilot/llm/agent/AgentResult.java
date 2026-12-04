package pl.course.copilot.llm.agent;

import pl.course.copilot.common.Proposal;

/** Outcome of the AGENT stage; tokens and latency are summed over the attempts. */
public record AgentResult(
		String messageMarkdown,
		AgentOutput output,
		Proposal finalProposal,
		boolean injectionDetected,
		String model,
		long latencyMs,
		long promptTokens,
		long completionTokens,
		Double cost,
		int attempts) {
}
