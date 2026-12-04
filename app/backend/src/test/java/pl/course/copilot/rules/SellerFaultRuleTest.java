package pl.course.copilot.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static pl.course.copilot.rules.RuleFixtures.*;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;

class SellerFaultRuleTest {

	@Test
	void onlyWrongItemAndTransportDamageAreSellerFault() {
		for (ReasonCategory reason : ReasonCategory.values()) {
			var in = switch (reason.type()) {
				case RETURN -> returnCase(reason, "2026-06-25", BUSINESS);
				case COMPLAINT -> complaint(reason, "2026-06-25", 1L, "Nexon X15");
			};
			boolean seller = reason == ReasonCategory.WRONG_ITEM_DELIVERED || reason == ReasonCategory.DAMAGED_IN_TRANSPORT;
			assertThat(outcome(in, RuleId.R7)).as(reason.name())
					.isEqualTo(seller ? RuleOutcome.SPELNIONA : RuleOutcome.NIE_DOTYCZY);
		}
	}

	@Test
	void inputShowsTheReasonCategory() {
		var r = rule(engine().evaluate(returnCase(ReasonCategory.WRONG_ITEM_DELIVERED, "2026-06-25", BUSINESS)), RuleId.R7);
		assertThat(r.inputs()).containsEntry("kategoria przyczyny", "Dostarczono niewłaściwy produkt");
	}
}
