package pl.course.copilot.eval;

import java.util.List;

/** Agreement of one gate group, with the ids that disagree. */
public record GateStats(
		Gate gate,
		int total,
		int decisionAgreed,
		int nextStepAgreed,
		List<String> decisionDisagreeIds,
		List<String> nextStepDisagreeIds) {

	public double decisionPct() {
		return total == 0 ? 100.0 : 100.0 * decisionAgreed / total;
	}

	public double nextStepPct() {
		return total == 0 ? 100.0 : 100.0 * nextStepAgreed / total;
	}
}
