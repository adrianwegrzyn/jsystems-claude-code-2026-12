package pl.course.copilot.decision;

import pl.course.copilot.common.AppliedThresholds;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.JudgmentId;

/**
 * The four configured thresholds (ADR-003 3.4), each in (0, 1]. The JEV stage uses it to fill
 * {@code threshold} and {@code lowConfidence} of every {@link Judgment}; precedence itself only reads those
 * two fields, so there is one source of truth for "low confidence": probability &lt; threshold, equality passes.
 */
public record ThresholdPolicy(double j1, double j2, double j3, double j4) {

	public ThresholdPolicy {
		check("j1", j1);
		check("j2", j2);
		check("j3", j3);
		check("j4", j4);
	}

	private static void check(String name, double value) {
		if (!(value > 0.0 && value <= 1.0)) {
			throw new IllegalArgumentException("Threshold " + name + " must be in (0, 1], got " + value);
		}
	}

	public static ThresholdPolicy from(AppliedThresholds t) {
		return new ThresholdPolicy(t.j1(), t.j2(), t.j3(), t.j4());
	}

	public double judgmentThreshold(JudgmentId id) {
		return switch (id) {
			case J1 -> j1;
			case J2 -> j2;
			case J3 -> j3;
			case J4 -> j4;
		};
	}

	/** Low confidence: probability below the threshold; equality passes. A NaN probability counts as low. */
	public boolean isLow(double probability, JudgmentId id) {
		return !(probability >= judgmentThreshold(id));
	}

	/** A judgment with its threshold and low-confidence mark filled from this policy. */
	public Judgment judgment(JudgmentId id, String value, double probability, boolean applicable) {
		return new Judgment(id, id.labelPl(), value, probability, judgmentThreshold(id), isLow(probability, id),
				applicable);
	}
}
