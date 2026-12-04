package pl.course.copilot.decision;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.ImageDescription.ImageQuality;
import pl.course.copilot.common.ImageDescription.SignsOfUse;
import pl.course.copilot.common.ImageDescription.Tristate;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.JudgmentId;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.common.RuleResult;

/**
 * ADR-003 3.5 as one total, pure function: no I/O, no clock, no customer history. Steps 1-2 (hard rules) fix the
 * decision; nothing can change it afterwards. Low confidence is read from each judgment
 * ({@code probability < threshold}), filled by {@link ThresholdPolicy}.
 */
public final class DecisionPrecedence {

	/** R2 input key and the values RuleEngine writes for a failed R2. */
	static final String R2_STATUS_KEY = "status zamówienia";
	static final String R2_CANCELLED = "anulowane";

	private static final String INJECTION_NOTE = " Wykryto próbę manipulacji w treści zgłoszenia.";
	private static final String MODEL_FAILED_NOTE = " Etap modelu zakończył się błędem.";
	private static final String SELLER_FAULT_NOTE = " Przyczyna leży po stronie sklepu — wymagana weryfikacja.";

	public Proposal decide(PrecedenceInput in) {
		Map<RuleId, RuleResult> rules = indexRules(in.rules());
		RuleOutcome r1 = outcome(rules, RuleId.R1);
		RuleOutcome r4 = outcome(rules, RuleId.R4);
		RuleOutcome r5 = outcome(rules, RuleId.R5);
		RuleOutcome r6 = outcome(rules, RuleId.R6);
		boolean sellerFault = outcome(rules, RuleId.R7) == RuleOutcome.SPELNIONA;

		// Step 1: cancelled order. Any other failed R2 is a pending order (step 3).
		RuleResult r2 = rules.get(RuleId.R2);
		boolean r2Failed = r2 != null && r2.result() == RuleOutcome.NIESPELNIONA;
		if (r2Failed && isCancelled(r2)) {
			return hardRule(ReasonCode.STEP1_CANCELLED, NextStep.READY, sellerFault, in);
		}

		// Step 2: return window or warranty expired.
		boolean windowFailed = r4 == RuleOutcome.NIESPELNIONA;
		boolean warrantyFailed = r5 == RuleOutcome.NIESPELNIONA;
		if (windowFailed || warrantyFailed) {
			boolean orderConfirmed = r1 == RuleOutcome.SPELNIONA;
			ReasonCode code = orderConfirmed
					? (windowFailed ? ReasonCode.STEP2A_RETURN_WINDOW : ReasonCode.STEP2A_WARRANTY)
					: (windowFailed ? ReasonCode.STEP2B_RETURN_WINDOW : ReasonCode.STEP2B_WARRANTY);
			return hardRule(code, orderConfirmed ? NextStep.READY : NextStep.NEEDS_REVIEW, sellerFault, in);
		}

		// Candidate decision (steps 4b -> 7); null when the judgments are missing or unusable.
		Judgments js = Judgments.of(in, r6);
		Candidate cand = js.usable() ? candidate(in, rules, js) : null;

		// Step 3 triggers.
		boolean notQualifyingMatch = r6 == RuleOutcome.NIE_KWALIFIKUJE_SIE && js.isTak(JudgmentId.J1);
		boolean noOrder = r1 != RuleOutcome.SPELNIONA;

		Decision decision;
		List<JudgmentId> used;
		NextStep next;
		ReasonCode code;

		if (sellerFault) {
			decision = Decision.ACCEPTED;
			used = List.of();
			next = NextStep.NEEDS_REVIEW;
			code = ReasonCode.STEP3_SELLER_FAULT;
		} else if (notQualifyingMatch) {
			decision = Decision.REJECTED;
			used = List.of(JudgmentId.J1);
			next = NextStep.NEEDS_REVIEW;
			code = ReasonCode.STEP3_NOT_QUALIFYING_MATCH;
		} else if (cand == null) {
			decision = null;
			used = List.of();
			next = NextStep.NEEDS_REVIEW;
			code = ReasonCode.NO_PROPOSAL_MODEL_FAILED;
		} else {
			decision = cand.decision();
			used = cand.used();
			next = cand.next();
			code = cand.code();
			if (noOrder || r2Failed || in.modelStageFailed() || in.injectionDetected()) {
				next = NextStep.NEEDS_REVIEW;
				code = noOrder ? ReasonCode.STEP3_NO_ORDER
						: r2Failed ? ReasonCode.STEP3_PENDING
						: in.modelStageFailed() ? ReasonCode.STEP3_MODEL_FAILED
						: ReasonCode.STEP3_INJECTION;
			} else if (decision == Decision.PARTIAL_REFUND && cand.next() != NextStep.NEEDS_REVIEW) {
				next = NextStep.NEEDS_REVIEW;
				code = ReasonCode.STEP3_PARTIAL_REFUND;
			}
		}

		// Step 7c (A2): J3 differs from the decision of steps 3-6. Step 7 and 4b take J3 itself, so only
		// the other steps can conflict. J3 is read even when J4 is unusable.
		boolean conflict = decision != null && js.decision() != null && js.decision() != decision;
		if (conflict) {
			used = withJ3(used);
		}

		// Step 4: a used judgment below its threshold forces verification.
		List<JudgmentId> low = new ArrayList<>();
		for (JudgmentId id : used) {
			Judgment j = js.get(id);
			if (j != null && isLow(j)) {
				low.add(id);
			}
		}
		if (!low.isEmpty() && next != NextStep.NEEDS_REVIEW) {
			next = NextStep.NEEDS_REVIEW;
			code = ReasonCode.STEP4_LOW_CONFIDENCE;
		}
		if (conflict && next != NextStep.NEEDS_REVIEW) {
			next = NextStep.NEEDS_REVIEW;
			code = ReasonCode.STEP7C_CONFLICT;
		}

		return new Proposal(decision, next, code.name(), code.reasonLinePl(), false, used, low, conflict, false,
				in.injectionDetected());
	}

	/**
	 * Step 8. A disagreeing agent and/or an injection reported by the agent raise the next step to
	 * NEEDS_REVIEW; the decision is never changed (hard rules included). Idempotent.
	 */
	public Proposal applyAgentReading(Proposal proposal, boolean agrees, boolean injectionSuspected) {
		Proposal p = proposal;
		if (!agrees) {
			p = disagree(p);
		}
		if (injectionSuspected) {
			p = suspectInjection(p);
		}
		return p;
	}

	private static Proposal disagree(Proposal p) {
		if (p.agentConflict() && p.nextStep() == NextStep.NEEDS_REVIEW) {
			return p;
		}
		String prefix = ReasonCode.STEP8_AGENT_CONFLICT.reasonLinePl();
		return new Proposal(p.decision(), NextStep.NEEDS_REVIEW, ReasonCode.STEP8_AGENT_CONFLICT.name(),
				prefixed(prefix, p.reasonLinePl()), p.decidedByHardRule(), p.judgmentsUsed(), p.lowConfidence(),
				p.j3Conflict(), true, p.injectionDetected());
	}

	private static Proposal suspectInjection(Proposal p) {
		if (p.injectionDetected() && p.nextStep() == NextStep.NEEDS_REVIEW) {
			return p;
		}
		boolean conflictCode = ReasonCode.STEP8_AGENT_CONFLICT.name().equals(p.reasonCode());
		String code = conflictCode ? p.reasonCode() : ReasonCode.STEP8_AGENT_INJECTION.name();
		String line = conflictCode
				? (p.reasonLinePl().contains(INJECTION_NOTE) ? p.reasonLinePl() : p.reasonLinePl() + INJECTION_NOTE)
				: prefixed(ReasonCode.STEP8_AGENT_INJECTION.reasonLinePl(), p.reasonLinePl());
		return new Proposal(p.decision(), NextStep.NEEDS_REVIEW, code, line, p.decidedByHardRule(), p.judgmentsUsed(),
				p.lowConfidence(), p.j3Conflict(), p.agentConflict(), true);
	}

	private static String prefixed(String prefix, String line) {
		return line.startsWith(prefix) ? line : prefix + " " + line;
	}

	// ---- candidate (steps 4b-7) ----

	private record Candidate(Decision decision, NextStep next, ReasonCode code, List<JudgmentId> used) {
	}

	private Candidate candidate(PrecedenceInput in, Map<RuleId, RuleResult> rules, Judgments js) {
		ImageDescription img = in.image();
		Decision j3 = js.decision();
		NextStep j4 = js.nextStep();
		RuleOutcome r4 = outcome(rules, RuleId.R4);
		RuleOutcome r6 = outcome(rules, RuleId.R6);
		boolean complaint = in.caseType() == CaseType.COMPLAINT;
		boolean ret = in.caseType() == CaseType.RETURN;
		boolean r6HasEntry = r6 == RuleOutcome.KWALIFIKUJE_SIE || r6 == RuleOutcome.NIE_KWALIFIKUJE_SIE;

		// 4b: J4 asks (confidently) or the image is unclear / not a device.
		boolean j4Asks = j4 == NextStep.ASK_CUSTOMER && !isLow(js.get(JudgmentId.J4));
		boolean imageUnusable = img != null && img.imageQuality() != null && img.imageQuality() != ImageQuality.OK;
		if (j4Asks || imageUnusable) {
			return new Candidate(j3, NextStep.ASK_CUSTOMER, ReasonCode.STEP4B_ASK_CUSTOMER,
					List.of(JudgmentId.J4, JudgmentId.J3));
		}
		if (complaint) {
			// 5a
			if (r6 == RuleOutcome.KWALIFIKUJE_SIE && js.isTak(JudgmentId.J1) && js.isNie(JudgmentId.J2)) {
				return new Candidate(Decision.ACCEPTED, NextStep.READY, ReasonCode.STEP5A_KNOWN_ISSUE,
						List.of(JudgmentId.J1, JudgmentId.J2));
			}
			// 5b
			if (js.isTak(JudgmentId.J2)) {
				return new Candidate(Decision.REJECTED, NextStep.READY, ReasonCode.STEP5B_USER_DAMAGE,
						List.of(JudgmentId.J2));
			}
			// 5c (A3: a card entry whose symptom does not match, J1 = nie, goes to diagnosis as well)
			boolean noQualifyingIssue = r6 == RuleOutcome.BRAK_KARTY_PRODUKTU || r6 == RuleOutcome.BRAK_ZNANEGO_PROBLEMU
					|| r6 == RuleOutcome.BRAK_DANYCH || (r6HasEntry && js.isNie(JudgmentId.J1));
			if (noQualifyingIssue && js.isNie(JudgmentId.J2)) {
				return new Candidate(j3, NextStep.NEEDS_REVIEW, ReasonCode.STEP5C_SERVICE_DIAGNOSIS,
						List.of(JudgmentId.J2, JudgmentId.J3));
			}
		}
		if (ret && r4 == RuleOutcome.SPELNIONA && img != null) {
			SignsOfUse signs = img.signsOfUse();
			Tristate complete = img.appearsComplete();
			Tristate box = img.inOriginalBox();
			boolean damage = img.damageVisible();
			// 6a (A4: UNKNOWN never blocks)
			if (js.isNie(JudgmentId.J2) && signs == SignsOfUse.NONE && complete != Tristate.NO && box != Tristate.NO
					&& !damage) {
				return new Candidate(Decision.ACCEPTED, NextStep.READY, ReasonCode.STEP6A_RETURN_UNUSED,
						List.of(JudgmentId.J2));
			}
			// 6b
			if ((signs == SignsOfUse.MINOR || complete == Tristate.NO || box == Tristate.NO) && !damage) {
				return new Candidate(Decision.PARTIAL_REFUND, NextStep.NEEDS_REVIEW, ReasonCode.STEP6B_PARTIAL_REFUND,
						List.of(JudgmentId.J2));
			}
			// 6c
			if ((js.isTak(JudgmentId.J2) && signs == SignsOfUse.CLEAR) || damage) {
				return new Candidate(Decision.REJECTED, NextStep.READY, ReasonCode.STEP6C_SIGNS_OF_USE,
						List.of(JudgmentId.J2));
			}
		}
		// 7: J3 and J4 decide.
		return new Candidate(j3, j4, ReasonCode.STEP7_JEV, List.of(JudgmentId.J3, JudgmentId.J4));
	}

	// ---- helpers ----

	/** Steps 1-2: the rule fixes the decision; injection, model failure and seller fault only raise the next step. */
	private Proposal hardRule(ReasonCode code, NextStep base, boolean sellerFault, PrecedenceInput in) {
		boolean raised = in.injectionDetected() || in.modelStageFailed() || sellerFault;
		NextStep next = raised ? NextStep.NEEDS_REVIEW : base;
		String line = code.reasonLinePl();
		if (sellerFault) {
			line += SELLER_FAULT_NOTE;
		}
		if (in.injectionDetected()) {
			line += INJECTION_NOTE;
		}
		if (in.modelStageFailed()) {
			line += MODEL_FAILED_NOTE;
		}
		return new Proposal(Decision.REJECTED, next, code.name(), line, true, List.of(), List.of(), false, false,
				in.injectionDetected());
	}

	private static boolean isLow(Judgment j) {
		return !(j.probability() >= j.threshold());
	}

	private static List<JudgmentId> withJ3(List<JudgmentId> used) {
		if (used.contains(JudgmentId.J3)) {
			return used;
		}
		List<JudgmentId> copy = new ArrayList<>(used);
		copy.add(JudgmentId.J3);
		return copy;
	}

	private static Map<RuleId, RuleResult> indexRules(List<RuleResult> list) {
		Map<RuleId, RuleResult> map = new EnumMap<>(RuleId.class);
		for (RuleResult r : list) {
			map.put(r.id(), r);
		}
		return map;
	}

	private static RuleOutcome outcome(Map<RuleId, RuleResult> rules, RuleId id) {
		RuleResult r = rules.get(id);
		return r == null ? RuleOutcome.BRAK_DANYCH : r.result();
	}

	/** A failed R2 is cancelled when its "status zamówienia" input is exactly what RuleEngine writes. */
	private static boolean isCancelled(RuleResult r2) {
		return r2.inputs() != null && R2_CANCELLED.equals(r2.inputs().get(R2_STATUS_KEY));
	}

	/** The judgments, parsed. J1 counts only when R6 is kwalifikuje się or nie kwalifikuje się (A9). */
	private static final class Judgments {
		private final Map<JudgmentId, Judgment> byId = new EnumMap<>(JudgmentId.class);
		private Decision decision;
		private NextStep nextStep;

		static Judgments of(PrecedenceInput in, RuleOutcome r6) {
			Judgments js = new Judgments();
			if (in.judgments() == null) {
				return js;
			}
			boolean j1Counts = r6 == RuleOutcome.KWALIFIKUJE_SIE || r6 == RuleOutcome.NIE_KWALIFIKUJE_SIE;
			for (Judgment j : in.judgments()) {
				if (j.id() == JudgmentId.J1 && !j1Counts) {
					continue;
				}
				js.byId.put(j.id(), j);
			}
			Judgment j3 = js.byId.get(JudgmentId.J3);
			Judgment j4 = js.byId.get(JudgmentId.J4);
			js.decision = j3 == null ? null : parse(Decision.class, j3.value());
			js.nextStep = j4 == null ? null : parse(NextStep.class, j4.value());
			return js;
		}

		/** Candidate steps need both J3 and J4. */
		boolean usable() {
			return decision != null && nextStep != null;
		}

		Judgment get(JudgmentId id) {
			return byId.get(id);
		}

		Decision decision() {
			return decision;
		}

		NextStep nextStep() {
			return nextStep;
		}

		boolean isTak(JudgmentId id) {
			Judgment j = byId.get(id);
			return j != null && "TAK".equalsIgnoreCase(j.value());
		}

		boolean isNie(JudgmentId id) {
			Judgment j = byId.get(id);
			return j != null && "NIE".equalsIgnoreCase(j.value());
		}

		private static <E extends Enum<E>> E parse(Class<E> type, String value) {
			if (value == null) {
				return null;
			}
			try {
				return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException e) {
				return null;
			}
		}
	}
}
