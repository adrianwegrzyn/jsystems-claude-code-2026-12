package pl.course.copilot.llm.jev;

import java.util.List;
import java.util.Map;

import pl.course.copilot.common.Decision;
import pl.course.copilot.common.ErrorCode;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.JudgmentId;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.config.AppProperties.Thresholds;
import pl.course.copilot.llm.StageFailure;
import pl.course.copilot.llm.client.JevAnswer;

/** Fail-closed mapping of Jev answers to judgments (ADR-002 section 3.3, AC-21, AC-22, TAC-002-04). */
public final class JevAnswerValidator {

	private JevAnswerValidator() {
	}

	public static List<Judgment> validate(Map<String, JevAnswer> answers, boolean j1Applicable, Thresholds t) {
		if (answers == null) {
			throw invalid("no answers");
		}
		for (Map.Entry<String, JevAnswer> e : answers.entrySet()) {
			if (e.getValue() != null && "refusal".equals(e.getValue().type())) {
				throw new StageFailure(ErrorCode.JEV_REFUSAL, "Jev refused to answer " + e.getKey());
			}
		}
		Judgment j1 = yesNo(JudgmentId.J1, answers.get(JevRequestBuilder.J1), t.j1(), j1Applicable);
		Judgment j2 = yesNo(JudgmentId.J2, answers.get(JevRequestBuilder.J2), t.j2(), true);
		Judgment j3 = choice(JudgmentId.J3, answers.get(JevRequestBuilder.J3), t.j3(), code -> switch (code) {
			case "accepted" -> Decision.ACCEPTED.code();
			case "rejected" -> Decision.REJECTED.code();
			case "partial_refund" -> Decision.PARTIAL_REFUND.code();
			default -> null;
		});
		Judgment j4 = choice(JudgmentId.J4, answers.get(JevRequestBuilder.J4), t.j4(), code -> switch (code) {
			case "ready" -> NextStep.READY.code();
			case "needs_review" -> NextStep.NEEDS_REVIEW.code();
			case "ask_customer" -> NextStep.ASK_CUSTOMER.code();
			default -> null;
		});
		return List.of(j1, j2, j3, j4);
	}

	private static Judgment yesNo(JudgmentId id, JevAnswer a, double threshold, boolean applicable) {
		if (a == null || !"noul".equals(a.type())) {
			throw invalid(id + " must be a noul answer");
		}
		Double noul = a.noul();
		if (noul == null || !inRange(noul)) {
			throw invalid(id + " noul is missing or outside [0, 1]");
		}
		double probability = round(Math.max(noul, 1 - noul));
		return new Judgment(id, id.labelPl(), noul >= 0.5 ? "TAK" : "NIE", probability, threshold,
				probability < threshold, applicable);
	}

	private static Judgment choice(JudgmentId id, JevAnswer a, double threshold,
			java.util.function.Function<String, String> mapper) {
		if (a == null || !"choice".equals(a.type())) {
			throw invalid(id + " must be a choice answer");
		}
		String key = a.choice();
		String value = key == null ? null : mapper.apply(key);
		if (value == null) {
			throw invalid(id + " choice is missing or not one of the defined keys");
		}
		Map<String, Double> p = a.probabilities();
		if (p == null || p.get(key) == null) {
			throw invalid(id + " probabilities lack the chosen key");
		}
		for (Double v : p.values()) {
			if (v == null || !inRange(v)) {
				throw invalid(id + " has a probability outside [0, 1]");
			}
		}
		double probability = round(p.get(key));
		return new Judgment(id, id.labelPl(), value, probability, threshold, probability < threshold, true);
	}

	private static boolean inRange(double v) {
		return !Double.isNaN(v) && v >= 0 && v <= 1;
	}

	/** Removes binary floating-point noise so a probability equal to its threshold compares as equal. */
	private static double round(double v) {
		return Math.round(v * 1_000_000d) / 1_000_000d;
	}

	private static StageFailure invalid(String message) {
		return new StageFailure(ErrorCode.JEV_INVALID_ANSWER, message);
	}
}
