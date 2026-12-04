package pl.course.copilot.llm.agent;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import pl.course.copilot.common.Proposal;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.common.RuleResult;
import pl.course.copilot.decision.ReasonCode;

/**
 * The rules that determined a proposal, for the "Podstawa:" line (AC-27). R1 is always included. Mapping by reason code:
 * <ul>
 * <li>STEP1_CANCELLED: R1, R2</li>
 * <li>STEP2A_RETURN_WINDOW, STEP2B_RETURN_WINDOW: R1, R4</li>
 * <li>STEP2A_WARRANTY, STEP2B_WARRANTY: R1, R5</li>
 * <li>STEP3_NO_ORDER, NO_PROPOSAL_MODEL_FAILED: R1</li>
 * <li>STEP3_PENDING: R1, R2</li>
 * <li>STEP3_SELLER_FAULT: R1, R7</li>
 * <li>STEP3_NOT_QUALIFYING_MATCH, STEP5A_KNOWN_ISSUE, STEP5C_SERVICE_DIAGNOSIS: R1, R5, R6</li>
 * <li>STEP5B_USER_DAMAGE: R1, R5</li>
 * <li>STEP6A, STEP6B, STEP6C: R1, R4</li>
 * <li>every other code (steps 3 injection/model failure, 4, 4b, 7, 7c, 8 keep the underlying case): R1 plus every rule
 * that applies to the case, i.e. R2 when failed and R4, R5, R6, R7 unless "nie dotyczy" or "brak danych"</li>
 * </ul>
 * Rules missing from the list are skipped; the result is in rule-id order.
 */
public final class BasisRules {

	private BasisRules() {
	}

	public static List<RuleResult> forProposal(Proposal proposal, List<RuleResult> rules) {
		Set<RuleId> wanted = EnumSet.of(RuleId.R1);
		ReasonCode code = parse(proposal.reasonCode());
		if (code == null) {
			addApplicable(wanted, rules);
		}
		else {
			switch (code) {
				case STEP1_CANCELLED, STEP3_PENDING -> wanted.add(RuleId.R2);
				case STEP2A_RETURN_WINDOW, STEP2B_RETURN_WINDOW, STEP6A_RETURN_UNUSED, STEP6B_PARTIAL_REFUND,
						STEP6C_SIGNS_OF_USE -> wanted.add(RuleId.R4);
				case STEP2A_WARRANTY, STEP2B_WARRANTY, STEP5B_USER_DAMAGE -> wanted.add(RuleId.R5);
				case STEP3_NO_ORDER, NO_PROPOSAL_MODEL_FAILED -> {
				}
				case STEP3_SELLER_FAULT -> wanted.add(RuleId.R7);
				case STEP3_NOT_QUALIFYING_MATCH, STEP5A_KNOWN_ISSUE, STEP5C_SERVICE_DIAGNOSIS -> {
					wanted.add(RuleId.R5);
					wanted.add(RuleId.R6);
				}
				default -> addApplicable(wanted, rules);
			}
		}
		List<RuleResult> basis = new ArrayList<>();
		for (RuleId id : wanted) {
			rules.stream().filter(r -> r.id() == id).findFirst().ifPresent(basis::add);
		}
		return basis;
	}

	private static void addApplicable(Set<RuleId> wanted, List<RuleResult> rules) {
		for (RuleResult r : rules) {
			RuleOutcome o = r.result();
			switch (r.id()) {
				case R2 -> {
					if (o == RuleOutcome.NIESPELNIONA) {
						wanted.add(RuleId.R2);
					}
				}
				case R4, R5, R6, R7 -> {
					if (o != RuleOutcome.NIE_DOTYCZY && o != RuleOutcome.BRAK_DANYCH) {
						wanted.add(r.id());
					}
				}
				default -> {
				}
			}
		}
	}

	private static ReasonCode parse(String code) {
		try {
			return code == null ? null : ReasonCode.valueOf(code);
		}
		catch (IllegalArgumentException e) {
			return null;
		}
	}
}
