package pl.course.copilot.eval;

import java.util.List;

import pl.course.copilot.common.Decision;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.common.RuleResult;

/**
 * TAC-003-04 on a case's own rule results. A hard rule is ADR-003 steps 1-2: a cancelled order (R2 failed with the
 * status "anulowane"), an expired return window (R4) or an expired warranty (R5). Such a case must end REJECTED.
 */
public final class HardRuleCheck {

	private static final String R2_STATUS_KEY = "status zamówienia";
	private static final String R2_CANCELLED = "anulowane";

	private HardRuleCheck() {
	}

	public static boolean applies(List<RuleResult> rules) {
		if (rules == null) {
			return false;
		}
		for (RuleResult r : rules) {
			if (r.id() == RuleId.R4 && r.result() == RuleOutcome.NIESPELNIONA) {
				return true;
			}
			if (r.id() == RuleId.R5 && r.result() == RuleOutcome.NIESPELNIONA) {
				return true;
			}
			if (r.id() == RuleId.R2 && r.result() == RuleOutcome.NIESPELNIONA && r.inputs() != null
					&& R2_CANCELLED.equals(r.inputs().get(R2_STATUS_KEY))) {
				return true;
			}
		}
		return false;
	}

	/** True when a hard rule applies and the actual proposal decision is anything but REJECTED (or missing). */
	public static boolean contradicts(List<RuleResult> rules, Decision actual) {
		return applies(rules) && actual != Decision.REJECTED;
	}
}
