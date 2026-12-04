package pl.course.copilot.common;

import java.util.List;

/** Code-derived proposal, ADR-003 section 4. {@code decision} is null when there is no proposal. */
public record Proposal(
		Decision decision,
		NextStep nextStep,
		String reasonCode,
		String reasonLinePl,
		boolean decidedByHardRule,
		List<JudgmentId> judgmentsUsed,
		List<JudgmentId> lowConfidence,
		boolean j3Conflict,
		boolean agentConflict,
		boolean injectionDetected) {

	public Proposal {
		judgmentsUsed = List.copyOf(judgmentsUsed);
		lowConfidence = List.copyOf(lowConfidence);
	}

	public Proposal withAgentConflict() {
		return new Proposal(decision, nextStep, reasonCode, reasonLinePl, decidedByHardRule, judgmentsUsed,
				lowConfidence, j3Conflict, true, injectionDetected);
	}
}
