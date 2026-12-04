package pl.course.copilot.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static pl.course.copilot.rules.RuleFixtures.*;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;

class WarrantyRuleTest {

	private static RuleInput complaintOn(String purchase, String business) {
		return complaint(ReasonCategory.BATTERY_ISSUE, purchase, 2L, "Nexon X13 Air")
				.withBusinessDate(LocalDate.parse(business));
	}

	@Test
	void lastDayOfWarrantyIsCovered() {
		var r = rule(engine().evaluate(complaintOn("2024-07-01", "2026-07-01")), RuleId.R5);
		assertThat(r.result()).isEqualTo(RuleOutcome.SPELNIONA);
		assertThat(r.inputs()).containsEntry("koniec gwarancji", "2026-07-01");
	}

	@Test
	void dayAfterWarrantyIsNotCovered() {
		assertThat(outcome(complaintOn("2024-07-01", "2026-07-02"), RuleId.R5)).isEqualTo(RuleOutcome.NIESPELNIONA);
	}

	@Test
	void monthEndIsClamped() {
		assertThat(rule(engine().evaluate(complaintOn("2024-01-31", "2026-01-31")), RuleId.R5).inputs())
				.containsEntry("koniec gwarancji", "2026-01-31");
		var leap = rule(engine().evaluate(complaintOn("2024-02-29", "2026-02-28")), RuleId.R5);
		assertThat(leap.inputs()).containsEntry("koniec gwarancji", "2026-02-28");
		assertThat(leap.result()).isEqualTo(RuleOutcome.SPELNIONA);
		assertThat(outcome(complaintOn("2024-02-29", "2026-03-01"), RuleId.R5)).isEqualTo(RuleOutcome.NIESPELNIONA);
	}

	@Test
	void wrongItemReturnIsCheckedAgainstWarranty() {
		var in = returnCase(ReasonCategory.WRONG_ITEM_DELIVERED, "2024-07-01", LocalDate.parse("2026-07-02"));
		assertThat(outcome(in, RuleId.R5)).isEqualTo(RuleOutcome.NIESPELNIONA);
	}

	@Test
	void otherReturnsDoNotCheckWarranty() {
		assertThat(outcome(returnCase(ReasonCategory.CHANGED_MIND, "2024-07-01", BUSINESS), RuleId.R5))
				.isEqualTo(RuleOutcome.NIE_DOTYCZY);
	}
}
