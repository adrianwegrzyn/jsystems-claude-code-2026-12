package pl.course.copilot.decision;

import static pl.course.copilot.decision.PrecedenceFixtures.*;

import java.util.ArrayList;
import java.util.List;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.ImageDescription.ImageQuality;
import pl.course.copilot.common.ImageDescription.SignsOfUse;
import pl.course.copilot.common.ImageDescription.Tristate;
import pl.course.copilot.common.JudgmentId;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.RuleOutcome;

/** The ADR-003 3.5 table (as updated by review decisions A1-A9), one named row per step/trigger. */
final class PrecedenceRows {

	/** {@code used} null = not asserted. */
	record Row(String name, PrecedenceInput input, Decision decision, NextStep next, ReasonCode code, boolean hard,
			boolean conflict, List<JudgmentId> low, List<JudgmentId> used) {

		Row asConflict() {
			return new Row(name, input, decision, next, code, hard, true, low, used);
		}

		Row withLow(JudgmentId... ids) {
			return new Row(name, input, decision, next, code, hard, conflict, List.of(ids), used);
		}

		Row withUsed(JudgmentId... ids) {
			return new Row(name, input, decision, next, code, hard, conflict, low, List.of(ids));
		}

		@Override
		public String toString() {
			return name;
		}
	}

	private static final CaseType C = CaseType.COMPLAINT;
	private static final CaseType R = CaseType.RETURN;
	private static final RuleOutcome S = RuleOutcome.SPELNIONA;
	private static final RuleOutcome N = RuleOutcome.NIESPELNIONA;
	private static final RuleOutcome KW = RuleOutcome.KWALIFIKUJE_SIE;
	private static final RuleOutcome NKW = RuleOutcome.NIE_KWALIFIKUJE_SIE;
	private static final Decision ACC = Decision.ACCEPTED;
	private static final Decision REJ = Decision.REJECTED;
	private static final Decision PART = Decision.PARTIAL_REFUND;
	private static final NextStep READY = NextStep.READY;
	private static final NextStep REVIEW = NextStep.NEEDS_REVIEW;
	private static final NextStep ASK = NextStep.ASK_CUSTOMER;

	private PrecedenceRows() {
	}

	private static Row row(String name, PrecedenceInput in, Decision d, NextStep n, ReasonCode c) {
		return new Row(name, in, d, n, c, false, false, List.of(), null);
	}

	private static Row hard(String name, PrecedenceInput in, NextStep n, ReasonCode c) {
		return new Row(name, in, REJ, n, c, true, false, List.of(), List.of());
	}

	static List<Row> all() {
		List<Row> rows = new ArrayList<>();
		// Jev says "accepted, ready" with high probability: must never beat a hard rule.
		var jevAccepts = judgments("TAK", "NIE", "ACCEPTED", "READY");

		// ---- step 1, 2a, 2b: decision fixed, next step READY unless injection / model failure / R7 ----
		rows.add(hard("step1 cancelled order", input(C, Rules.complaint().cancelled(), jevAccepts, null, false, false),
				READY, ReasonCode.STEP1_CANCELLED));
		rows.add(hard("step1 cancelled order wins over missing data",
				input(R, Rules.ret().cancelled().r1(RuleOutcome.BRAK_DANYCH), null, null, false, true), REVIEW,
				ReasonCode.STEP1_CANCELLED));
		rows.add(hard("step1 cancelled + seller fault raises next step",
				input(C, Rules.complaint().cancelled().r7(S), jevAccepts, null, false, false), REVIEW,
				ReasonCode.STEP1_CANCELLED));
		rows.add(hard("step2a return window expired", input(R, Rules.ret().r4(N), jevAccepts, null, false, false), READY,
				ReasonCode.STEP2A_RETURN_WINDOW));
		rows.add(hard("step2a warranty expired", input(C, Rules.complaint().r5(N), jevAccepts, null, false, false), READY,
				ReasonCode.STEP2A_WARRANTY));
		rows.add(hard("step2a wrong item past warranty (A5): seller fault raises next step",
				input(R, Rules.ret().r4(RuleOutcome.NIE_DOTYCZY).r5(N).r7(S), jevAccepts, null, false, false), REVIEW,
				ReasonCode.STEP2A_WARRANTY));
		rows.add(hard("step2b window expired, order not found", input(R, Rules.ret().r1(N).r4(N), jevAccepts, null, false, false),
				REVIEW, ReasonCode.STEP2B_RETURN_WINDOW));
		rows.add(hard("step2b warranty expired, order not provided",
				input(C, Rules.complaint().r1(RuleOutcome.BRAK_DANYCH).r5(N), jevAccepts, null, false, false), REVIEW,
				ReasonCode.STEP2B_WARRANTY));
		rows.add(hard("hard rule + injection keeps decision, raises next step",
				input(R, Rules.ret().r4(N), jevAccepts, null, true, false), REVIEW, ReasonCode.STEP2A_RETURN_WINDOW));
		rows.add(hard("hard rule + model failure keeps decision, raises next step",
				input(C, Rules.complaint().r5(N), null, null, false, true), REVIEW, ReasonCode.STEP2A_WARRANTY));

		// ---- step 3 triggers ----
		var j5a = judgments("TAK", "NIE", "ACCEPTED", "READY");
		rows.add(row("step3 no order", input(C, Rules.complaint().r1(RuleOutcome.BRAK_DANYCH).r6(KW), j5a, null, false, false),
				ACC, REVIEW, ReasonCode.STEP3_NO_ORDER));
		rows.add(row("step3 order pending", input(C, Rules.complaint().pending().r6(KW), j5a, null, false, false), ACC,
				REVIEW, ReasonCode.STEP3_PENDING));
		rows.add(row("step3 seller fault accepts (A1: with judgments)",
				input(C, Rules.complaint().r7(S), judgments("NIE", "NIE", "ACCEPTED", "READY"), null, false, false), ACC,
				REVIEW, ReasonCode.STEP3_SELLER_FAULT).withUsed());
		rows.add(row("step3 seller fault accepts without Jev (A1)", input(C, Rules.complaint().r7(S), null, null, false, true),
				ACC, REVIEW, ReasonCode.STEP3_SELLER_FAULT));
		rows.add(row("step3 seller fault + J3 disagrees marks a conflict (A2)",
				input(C, Rules.complaint().r7(S), judgments("NIE", "NIE", "REJECTED", "READY"), null, false, false), ACC,
				REVIEW, ReasonCode.STEP3_SELLER_FAULT).asConflict());
		rows.add(row("step3 not-qualifying match rejects",
				input(C, Rules.complaint().r6(NKW), judgments("TAK", "NIE", "REJECTED", "READY"), null, false, false), REJ,
				REVIEW, ReasonCode.STEP3_NOT_QUALIFYING_MATCH).withUsed(JudgmentId.J1));
		rows.add(row("step3 not-qualifying match with J1 low is still a match, J1 reported low",
				input(C, Rules.complaint().r6(NKW), judgments("TAK", 0.5, "NIE", 0.9, "REJECTED", 0.9, "READY", 0.9), null,
						false, false), REJ, REVIEW, ReasonCode.STEP3_NOT_QUALIFYING_MATCH).withLow(JudgmentId.J1));
		rows.add(row("step3 not-qualifying match + J3 disagrees marks a conflict (A2)",
				input(C, Rules.complaint().r6(NKW), judgments("TAK", "NIE", "ACCEPTED", "READY"), null, false, false), REJ,
				REVIEW, ReasonCode.STEP3_NOT_QUALIFYING_MATCH).asConflict());
		rows.add(row("step3 model stage failed (judgments present)",
				input(C, Rules.complaint(), judgments("NIE", "TAK", "REJECTED", "READY"), null, false, true), REJ, REVIEW,
				ReasonCode.STEP3_MODEL_FAILED));
		rows.add(row("step3 injection detected",
				input(C, Rules.complaint(), judgments("NIE", "TAK", "REJECTED", "READY"), null, true, false), REJ, REVIEW,
				ReasonCode.STEP3_INJECTION));
		rows.add(row("step3 partial refund from step 7 (return without image)",
				input(R, Rules.ret(), judgments("NIE", "NIE", "PARTIAL_REFUND", "READY"), null, false, false), PART, REVIEW,
				ReasonCode.STEP3_PARTIAL_REFUND));
		rows.add(row("step3 over a 4b candidate gives review (A7)",
				input(C, Rules.complaint().r1(RuleOutcome.BRAK_DANYCH), judgments("NIE", "NIE", "ACCEPTED", "ASK_CUSTOMER"),
						null, false, false), ACC, REVIEW, ReasonCode.STEP3_NO_ORDER));
		rows.add(row("no proposal when JEV failed and no hard rule", input(C, Rules.complaint(), null, null, false, true),
				null, REVIEW, ReasonCode.NO_PROPOSAL_MODEL_FAILED));

		// ---- step 4 ----
		rows.add(row("step4 low confidence on a used judgment (5b, J2 0.5)",
				input(C, Rules.complaint(), judgments("NIE", 0.9, "TAK", 0.5, "REJECTED", 0.9, "READY", 0.9), null, false, false),
				REJ, REVIEW, ReasonCode.STEP4_LOW_CONFIDENCE).withLow(JudgmentId.J2));
		rows.add(row("step4 on 5a: J1 low", input(C, Rules.complaint().r6(KW),
				judgments("TAK", 0.5, "NIE", 0.9, "ACCEPTED", 0.9, "READY", 0.9), null, false, false), ACC, REVIEW,
				ReasonCode.STEP4_LOW_CONFIDENCE).withLow(JudgmentId.J1));
		rows.add(row("step4 on step 7: J3 low", input(R, Rules.ret(),
				judgments("NIE", 0.9, "NIE", 0.9, "REJECTED", 0.5, "READY", 0.9), null, false, false), REJ, REVIEW,
				ReasonCode.STEP4_LOW_CONFIDENCE).withLow(JudgmentId.J3));
		rows.add(row("step4 on step 7: J4 low", input(R, Rules.ret(),
				judgments("NIE", 0.9, "NIE", 0.9, "REJECTED", 0.9, "READY", 0.5), null, false, false), REJ, REVIEW,
				ReasonCode.STEP4_LOW_CONFIDENCE).withLow(JudgmentId.J4));
		rows.add(row("step4 on image-triggered 4b: J3 low (A6)", input(C, Rules.complaint(),
				judgments("NIE", 0.9, "NIE", 0.9, "REJECTED", 0.5, "READY", 0.9), complaintImage(ImageQuality.UNCLEAR), false,
				false), REJ, REVIEW, ReasonCode.STEP4_LOW_CONFIDENCE).withLow(JudgmentId.J3));
		rows.add(row("step4 on image-triggered 4b: J4 low (A6)", input(C, Rules.complaint(),
				judgments("NIE", 0.9, "NIE", 0.9, "REJECTED", 0.9, "READY", 0.5), complaintImage(ImageQuality.UNCLEAR), false,
				false), REJ, REVIEW, ReasonCode.STEP4_LOW_CONFIDENCE).withLow(JudgmentId.J4));
		rows.add(row("step4 J4 ask-customer below threshold gives no 4b (step 7 then step 4)",
				input(R, Rules.ret(), judgments("NIE", 0.9, "NIE", 0.9, "REJECTED", 0.9, "ASK_CUSTOMER", 0.5), null, false, false),
				REJ, REVIEW, ReasonCode.STEP4_LOW_CONFIDENCE).withLow(JudgmentId.J4));
		rows.add(row("step4 threshold equality is not low (J2 0.8)",
				input(C, Rules.complaint(), judgments("NIE", 0.9, "TAK", 0.8, "REJECTED", 0.9, "READY", 0.9), null, false, false),
				REJ, READY, ReasonCode.STEP5B_USER_DAMAGE));
		rows.add(row("step4 unused low judgment does not force review (J4 0.1 on 5b)",
				input(C, Rules.complaint(), judgments("NIE", 0.9, "TAK", 0.9, "REJECTED", 0.9, "ASK_CUSTOMER", 0.1), null, false, false),
				REJ, READY, ReasonCode.STEP5B_USER_DAMAGE));

		// ---- step 4b ----
		rows.add(row("step4b J4 confident ask-customer", input(C, Rules.complaint(),
				judgments("NIE", "NIE", "ACCEPTED", "ASK_CUSTOMER"), null, false, false), ACC, ASK, ReasonCode.STEP4B_ASK_CUSTOMER)
				.withUsed(JudgmentId.J4, JudgmentId.J3));
		rows.add(row("step4b unclear image", input(C, Rules.complaint(), judgments("NIE", "NIE", "REJECTED", "READY"),
				complaintImage(ImageQuality.UNCLEAR), false, false), REJ, ASK, ReasonCode.STEP4B_ASK_CUSTOMER));
		rows.add(row("step4b image is not a device", input(R, Rules.ret(), judgments("NIE", "NIE", "REJECTED", "READY"),
				complaintImage(ImageQuality.NOT_A_DEVICE), false, false), REJ, ASK, ReasonCode.STEP4B_ASK_CUSTOMER));

		// ---- step 5 (complaint) ----
		rows.add(row("step5a known issue qualifies", input(C, Rules.complaint().r6(KW),
				judgments("TAK", "NIE", "ACCEPTED", "NEEDS_REVIEW"), complaintImage(ImageQuality.OK), false, false), ACC,
				READY, ReasonCode.STEP5A_KNOWN_ISSUE).withUsed(JudgmentId.J1, JudgmentId.J2));
		rows.add(row("step5b user damage", input(C, Rules.complaint().r6(KW), judgments("TAK", "TAK", "REJECTED", "READY"),
				null, false, false), REJ, READY, ReasonCode.STEP5B_USER_DAMAGE).withUsed(JudgmentId.J2));
		rows.add(row("step5c no known-issue card", input(C, Rules.complaint().r6(RuleOutcome.BRAK_KARTY_PRODUKTU),
				judgments("NIE", "NIE", "REJECTED", "READY"), null, false, false), REJ, REVIEW,
				ReasonCode.STEP5C_SERVICE_DIAGNOSIS).withUsed(JudgmentId.J2, JudgmentId.J3));
		rows.add(row("step5c no known problem for the batch", input(C, Rules.complaint().r6(RuleOutcome.BRAK_ZNANEGO_PROBLEMU),
				judgments("NIE", "NIE", "ACCEPTED", "READY"), null, false, false), ACC, REVIEW,
				ReasonCode.STEP5C_SERVICE_DIAGNOSIS));
		rows.add(row("step5c no data for R6", input(C, Rules.complaint().r6(RuleOutcome.BRAK_DANYCH),
				judgments("NIE", "NIE", "REJECTED", "READY"), null, false, false), REJ, REVIEW,
				ReasonCode.STEP5C_SERVICE_DIAGNOSIS));
		rows.add(row("step5c not-qualifying entry and J1 = nie", input(C, Rules.complaint().r6(NKW),
				judgments("NIE", "NIE", "REJECTED", "READY"), null, false, false), REJ, REVIEW,
				ReasonCode.STEP5C_SERVICE_DIAGNOSIS));
		rows.add(row("step5c qualifying entry but J1 = nie (A3)", input(C, Rules.complaint().r6(KW),
				judgments("NIE", "NIE", "REJECTED", "READY"), null, false, false), REJ, REVIEW,
				ReasonCode.STEP5C_SERVICE_DIAGNOSIS));

		// ---- step 6 (return) ----
		rows.add(row("step6a unused return", input(R, Rules.ret(), judgments("NIE", "NIE", "ACCEPTED", "NEEDS_REVIEW"),
				returnImage(SignsOfUse.NONE, Tristate.YES, false), false, false), ACC, READY, ReasonCode.STEP6A_RETURN_UNUSED)
				.withUsed(JudgmentId.J2));
		rows.add(row("step6a UNKNOWN completeness and box never block (A4)", input(R, Rules.ret(),
				judgments("NIE", "NIE", "ACCEPTED", "READY"), returnImage(SignsOfUse.NONE, Tristate.UNKNOWN, Tristate.UNKNOWN, false),
				false, false), ACC, READY, ReasonCode.STEP6A_RETURN_UNUSED));
		rows.add(row("step6b minor signs of use", input(R, Rules.ret(), judgments("NIE", "NIE", "PARTIAL_REFUND", "READY"),
				returnImage(SignsOfUse.MINOR, Tristate.YES, false), false, false), PART, REVIEW,
				ReasonCode.STEP6B_PARTIAL_REFUND).withUsed(JudgmentId.J2));
		rows.add(row("step6b incomplete set", input(R, Rules.ret(), judgments("NIE", "NIE", "PARTIAL_REFUND", "READY"),
				returnImage(SignsOfUse.NONE, Tristate.NO, false), false, false), PART, REVIEW,
				ReasonCode.STEP6B_PARTIAL_REFUND));
		rows.add(row("step6b missing original box (A4)", input(R, Rules.ret(), judgments("NIE", "NIE", "PARTIAL_REFUND", "READY"),
				returnImage(SignsOfUse.NONE, Tristate.YES, Tristate.NO, false), false, false), PART, REVIEW,
				ReasonCode.STEP6B_PARTIAL_REFUND));
		rows.add(row("step6c clear signs of use with J2 = tak", input(R, Rules.ret(), judgments("NIE", "TAK", "REJECTED", "READY"),
				returnImage(SignsOfUse.CLEAR, Tristate.YES, false), false, false), REJ, READY, ReasonCode.STEP6C_SIGNS_OF_USE)
				.withUsed(JudgmentId.J2));
		rows.add(row("step6c visible damage rejects even with J2 = nie (A4)", input(R, Rules.ret(),
				judgments("NIE", "NIE", "REJECTED", "READY"), returnImage(SignsOfUse.NONE, Tristate.YES, true), false, false),
				REJ, READY, ReasonCode.STEP6C_SIGNS_OF_USE));
		rows.add(row("step6c visible damage beats minor signs (6b needs damageVisible = false)", input(R, Rules.ret(),
				judgments("NIE", "NIE", "REJECTED", "READY"), returnImage(SignsOfUse.MINOR, Tristate.NO, Tristate.NO, true), false,
				false), REJ, READY, ReasonCode.STEP6C_SIGNS_OF_USE));

		// ---- step 7 ----
		rows.add(row("step7 return where J2 and image disagree, J4 ready", input(R, Rules.ret(),
				judgments("NIE", "TAK", "REJECTED", "READY"), returnImage(SignsOfUse.NONE, Tristate.YES, false), false, false),
				REJ, READY, ReasonCode.STEP7_JEV).withUsed(JudgmentId.J3, JudgmentId.J4));
		rows.add(row("step7 follows J4 needs-review", input(R, Rules.ret(), judgments("NIE", "TAK", "ACCEPTED", "NEEDS_REVIEW"),
				returnImage(SignsOfUse.NONE, Tristate.YES, false), false, false), ACC, REVIEW, ReasonCode.STEP7_JEV));
		rows.add(row("step7 return without an image", input(R, Rules.ret(), judgments("NIE", "NIE", "REJECTED", "READY"), null,
				false, false), REJ, READY, ReasonCode.STEP7_JEV));
		rows.add(row("step7 complaint with R6 not applicable", input(C, Rules.complaint().r6(RuleOutcome.NIE_DOTYCZY),
				judgments("NIE", "NIE", "ACCEPTED", "READY"), null, false, false), ACC, READY, ReasonCode.STEP7_JEV));

		// ---- step 7c: J3 differs from a decision of steps 3-6 (A2) ----
		rows.add(row("step7c 5a decision, J3 disagrees", input(C, Rules.complaint().r6(KW),
				judgments("TAK", "NIE", "REJECTED", "READY"), null, false, false), ACC, REVIEW, ReasonCode.STEP7C_CONFLICT)
				.asConflict().withUsed(JudgmentId.J1, JudgmentId.J2, JudgmentId.J3));
		rows.add(row("step7c 5b decision, J3 disagrees", input(C, Rules.complaint(), judgments("NIE", "TAK", "ACCEPTED", "READY"),
				null, false, false), REJ, REVIEW, ReasonCode.STEP7C_CONFLICT).asConflict());
		rows.add(row("step7c 6a decision, J3 disagrees", input(R, Rules.ret(), judgments("NIE", "NIE", "REJECTED", "READY"),
				returnImage(SignsOfUse.NONE, Tristate.YES, false), false, false), ACC, REVIEW, ReasonCode.STEP7C_CONFLICT)
				.asConflict());
		rows.add(row("step7c 6c decision, J3 disagrees", input(R, Rules.ret(), judgments("NIE", "TAK", "ACCEPTED", "READY"),
				returnImage(SignsOfUse.CLEAR, Tristate.YES, false), false, false), REJ, REVIEW, ReasonCode.STEP7C_CONFLICT)
				.asConflict());
		rows.add(row("step7c 6b decision keeps its step code, conflict flag set", input(R, Rules.ret(),
				judgments("NIE", "NIE", "ACCEPTED", "READY"), returnImage(SignsOfUse.MINOR, Tristate.YES, false), false, false),
				PART, REVIEW, ReasonCode.STEP6B_PARTIAL_REFUND).asConflict());
		rows.add(row("step7c with J3 low reports low confidence first", input(C, Rules.complaint(),
				judgments("NIE", 0.9, "TAK", 0.9, "ACCEPTED", 0.5, "READY", 0.9), null, false, false), REJ, REVIEW,
				ReasonCode.STEP4_LOW_CONFIDENCE).asConflict().withLow(JudgmentId.J3));
		return rows;
	}
}
