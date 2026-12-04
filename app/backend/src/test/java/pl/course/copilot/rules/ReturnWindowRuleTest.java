package pl.course.copilot.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static pl.course.copilot.rules.RuleFixtures.*;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;

class ReturnWindowRuleTest {

	@Test
	void day14IsWithinTheWindow() {
		var r = rule(engine().evaluate(returnCase(ReasonCategory.CHANGED_MIND, "2026-06-17", BUSINESS)), RuleId.R4);
		assertThat(r.result()).isEqualTo(RuleOutcome.SPELNIONA);
		assertThat(r.inputs()).containsEntry("dni od zakupu", "14").containsEntry("limit", "14");
		assertThat(r.inputs().keySet()).containsExactly("dni od zakupu", "limit");
	}

	@Test
	void day15IsOutsideTheWindow() {
		var r = rule(engine().evaluate(returnCase(ReasonCategory.CHANGED_MIND, "2026-06-16", BUSINESS)), RuleId.R4);
		assertThat(r.result()).isEqualTo(RuleOutcome.NIESPELNIONA);
		assertThat(r.inputs()).containsEntry("dni od zakupu", "15").containsEntry("limit", "14");
	}

	@Test
	void wrongItemDeliveredIsNotSubjectToTheWindow() {
		assertThat(outcome(returnCase(ReasonCategory.WRONG_ITEM_DELIVERED, "2026-01-01", BUSINESS), RuleId.R4))
				.isEqualTo(RuleOutcome.NIE_DOTYCZY);
	}

	@Test
	void complaintIsNotSubjectToTheWindow() {
		assertThat(outcome(complaint(ReasonCategory.BATTERY_ISSUE, "2026-06-30", 1L, "Nexon X15"), RuleId.R4))
				.isEqualTo(RuleOutcome.NIE_DOTYCZY);
	}

	@Test
	void day0IsThePurchaseDate() {
		var r = rule(engine().evaluate(returnCase(ReasonCategory.CHANGED_MIND, "2026-07-01", BUSINESS)), RuleId.R3);
		assertThat(r.inputs()).containsEntry("dni od zakupu", "0");
	}
}
