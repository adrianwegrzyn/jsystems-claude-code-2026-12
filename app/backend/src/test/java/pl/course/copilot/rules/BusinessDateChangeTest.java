package pl.course.copilot.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static pl.course.copilot.rules.RuleFixtures.*;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleResult;

class BusinessDateChangeTest {

	private static final LocalDate LATER = LocalDate.parse("2026-08-01");

	private static List<RuleId> differing(RuleInput in) {
		List<RuleResult> a = engine().evaluate(in);
		List<RuleResult> b = engine().evaluate(in.withBusinessDate(LATER));
		return a.stream().filter(r -> !r.equals(rule(b, r.id()))).map(RuleResult::id).toList();
	}

	@Test
	void onlyDateDependentRulesDifferForAComplaint() {
		var in = complaint(ReasonCategory.BATTERY_ISSUE, "2026-06-17", 1L, "Nexon X15");
		assertThat(differing(in)).containsExactly(RuleId.R3, RuleId.R5);
	}

	@Test
	void onlyDateDependentRulesDifferForAReturn() {
		var in = returnCase(ReasonCategory.CHANGED_MIND, "2026-06-17", BUSINESS);
		assertThat(differing(in)).containsExactly(RuleId.R3, RuleId.R4);
	}

	@Test
	void outcomeFlipsWhenTheBusinessDateMovesPastTheWindow() {
		var in = returnCase(ReasonCategory.CHANGED_MIND, "2026-06-17", BUSINESS);
		assertThat(outcome(in, RuleId.R4)).isNotEqualTo(outcome(in.withBusinessDate(LATER), RuleId.R4));
	}
}
