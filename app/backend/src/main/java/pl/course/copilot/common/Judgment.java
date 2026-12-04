package pl.course.copilot.common;

/** One Jev judgment; {@code value} is TAK/NIE or a Decision/NextStep code. */
public record Judgment(
		JudgmentId id,
		String labelPl,
		String value,
		double probability,
		double threshold,
		boolean lowConfidence,
		boolean applicable) {
}
