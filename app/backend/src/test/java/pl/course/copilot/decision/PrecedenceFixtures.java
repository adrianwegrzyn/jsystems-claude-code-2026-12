package pl.course.copilot.decision;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.ImageDescription.ImageQuality;
import pl.course.copilot.common.ImageDescription.SignsOfUse;
import pl.course.copilot.common.ImageDescription.Tristate;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.JudgmentId;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.common.RuleResult;

/** Builders for synthetic precedence inputs (no real data, no model output). */
final class PrecedenceFixtures {

	static final ThresholdPolicy T80 = new ThresholdPolicy(0.8, 0.8, 0.8, 0.8);

	private PrecedenceFixtures() {
	}

	static RuleResult rule(RuleId id, RuleOutcome outcome, String explanation) {
		return new RuleResult(id, id.labelPl(), outcome, new LinkedHashMap<>(), explanation);
	}

	/** Mutable rule set with complaint/return baselines; R2 is written the way RuleEngine writes it. */
	static final class Rules {
		RuleOutcome r1 = RuleOutcome.SPELNIONA;
		RuleOutcome r2 = RuleOutcome.SPELNIONA;
		String r2Status = "zrealizowane";
		RuleOutcome r4 = RuleOutcome.NIE_DOTYCZY;
		RuleOutcome r5 = RuleOutcome.SPELNIONA;
		RuleOutcome r6 = RuleOutcome.BRAK_ZNANEGO_PROBLEMU;
		RuleOutcome r7 = RuleOutcome.NIE_DOTYCZY;

		static Rules complaint() {
			return new Rules();
		}

		static Rules ret() {
			Rules r = new Rules();
			r.r4 = RuleOutcome.SPELNIONA;
			r.r5 = RuleOutcome.NIE_DOTYCZY;
			r.r6 = RuleOutcome.NIE_DOTYCZY;
			return r;
		}

		Rules r1(RuleOutcome o) {
			r1 = o;
			return this;
		}

		Rules cancelled() {
			r2 = RuleOutcome.NIESPELNIONA;
			r2Status = "anulowane";
			return this;
		}

		Rules pending() {
			r2 = RuleOutcome.NIESPELNIONA;
			r2Status = "w realizacji";
			return this;
		}

		Rules r4(RuleOutcome o) {
			r4 = o;
			return this;
		}

		Rules r5(RuleOutcome o) {
			r5 = o;
			return this;
		}

		Rules r6(RuleOutcome o) {
			r6 = o;
			return this;
		}

		Rules r7(RuleOutcome o) {
			r7 = o;
			return this;
		}

		List<RuleResult> build() {
			LinkedHashMap<String, String> r2Inputs = new LinkedHashMap<>();
			r2Inputs.put("status zamówienia", r2Status);
			return List.of(
					rule(RuleId.R1, r1, "zamówienie"),
					new RuleResult(RuleId.R2, RuleId.R2.labelPl(), r2, r2Inputs, "Status zamówienia."),
					rule(RuleId.R3, RuleOutcome.SPELNIONA, "informacyjna"),
					rule(RuleId.R4, r4, "okno zwrotu"),
					rule(RuleId.R5, r5, "gwarancja"),
					rule(RuleId.R6, r6, "karta"),
					rule(RuleId.R7, r7, "kategoria"));
		}
	}

	/** A judgment with threshold 0.8 and the low-confidence mark filled the way the JEV stage fills it. */
	static Judgment j(JudgmentId id, String value, double probability) {
		return T80.judgment(id, value, probability, true);
	}

	static Judgment j(JudgmentId id, String value, double probability, boolean applicable) {
		return T80.judgment(id, value, probability, applicable);
	}

	/** J1..J4, all at probability 0.9. */
	static List<Judgment> judgments(String j1, String j2, String j3, String j4) {
		return judgments(j1, 0.9, j2, 0.9, j3, 0.9, j4, 0.9);
	}

	static List<Judgment> judgments(String j1, double p1, String j2, double p2, String j3, double p3, String j4,
			double p4) {
		List<Judgment> list = new ArrayList<>();
		list.add(j(JudgmentId.J1, j1, p1));
		list.add(j(JudgmentId.J2, j2, p2));
		list.add(j(JudgmentId.J3, j3, p3));
		list.add(j(JudgmentId.J4, j4, p4));
		return list;
	}

	static ImageDescription complaintImage(ImageQuality quality) {
		return new ImageDescription("urządzenie", quality, false, "opis", null, null, null, null, null, List.of());
	}

	static ImageDescription returnImage(SignsOfUse signs, Tristate complete, boolean damageVisible) {
		return returnImage(signs, complete, Tristate.YES, damageVisible);
	}

	static ImageDescription returnImage(SignsOfUse signs, Tristate complete, Tristate box, boolean damageVisible) {
		return new ImageDescription("urządzenie", ImageQuality.OK, damageVisible, "opis", signs, complete, box,
				Boolean.TRUE, null, List.of());
	}

	static PrecedenceInput input(CaseType type, Rules rules, List<Judgment> judgments, ImageDescription image,
			boolean injection, boolean modelFailed) {
		ReasonCategory category = type == CaseType.RETURN ? ReasonCategory.CHANGED_MIND : ReasonCategory.BATTERY_ISSUE;
		return new PrecedenceInput(type, category, rules.build(), judgments, image, injection, modelFailed);
	}
}
