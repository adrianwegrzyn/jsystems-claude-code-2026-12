package pl.course.copilot.eval;

import java.util.Map;

/** One threshold combination with the decision and next-step agreement (percent) per gate that has cases. */
public record SweepRow(
		double j1,
		double j2,
		double j3,
		double j4,
		Map<Gate, Double> decisionAgreement,
		Map<Gate, Double> nextStepAgreement) {
}
