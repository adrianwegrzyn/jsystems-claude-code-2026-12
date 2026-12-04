package pl.course.copilot.llm.guard;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.OrderVerification;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleResult;
import pl.course.copilot.llm.TestAppProperties;
import pl.course.copilot.rules.KnownIssueCatalogue;
import pl.course.copilot.rules.RuleEngine;
import pl.course.copilot.rules.RuleInput;

/**
 * The policy constants (14-day return window, 24-month warranty) are quoted, not computed, so the guard accepts them
 * even when no rule input carries them: R4 is "nie dotyczy" for complaints and wrong-item returns, and R5 never lists
 * the month count. Rule results come from the real {@link RuleEngine} (found in DecisionAgentIT flow 4.6, 2026-12-04).
 */
class NumberGuardPolicyConstantsTest {

	private static final LocalDate BUSINESS = LocalDate.of(2026, 7, 1);
	private static final RuleEngine ENGINE = new RuleEngine(new KnownIssueCatalogue(TestAppProperties.load()));
	private final NumberGuard guard = new NumberGuard();

	private static List<RuleResult> rules(CaseType type, ReasonCategory reason, LocalDate purchase) {
		return ENGINE.evaluate(new RuleInput(type, reason, OrderVerification.VERIFIED, "completed", purchase, "ORDER",
				13L, "Pixelon Edge 27", "4897", BUSINESS));
	}

	@Test
	void wrongItemReturnMayQuoteTheReturnWindowAndTheWarranty() {
		List<RuleResult> r = rules(CaseType.RETURN, ReasonCategory.WRONG_ITEM_DELIVERED, BUSINESS.minusDays(3));
		assertThat(r).filteredOn(x -> x.id() == RuleId.R4).singleElement()
				.satisfies(x -> assertThat(x.inputs()).doesNotContainKey("limit"));

		assertThat(guard.check("Termin 14 dni na zwrot nie ma tu zastosowania; gwarancja trwa 24 miesiące.", r,
				BUSINESS)).isEmpty();
	}

	@Test
	void complaintMayQuoteTheWarrantyLength() {
		List<RuleResult> r = rules(CaseType.COMPLAINT, ReasonCategory.BATTERY_ISSUE, BUSINESS.minusDays(30));

		assertThat(guard.check("Reklamacja mieści się w 24-miesięcznej gwarancji, czyli 24 miesiącach.", r, BUSINESS))
				.isEmpty();
		assertThat(guard.check("Gwarancja obowiązuje 24 miesiące.", r, BUSINESS)).isEmpty();
	}

	@Test
	void otherNumbersAreStillChecked() {
		List<RuleResult> r = rules(CaseType.RETURN, ReasonCategory.WRONG_ITEM_DELIVERED, BUSINESS.minusDays(3));

		assertThat(guard.check("Od zakupu minęło 14 dni.", r, BUSINESS)).isEmpty();
		assertThat(guard.check("Od zakupu minęło 5 dni.", r, BUSINESS)).singleElement()
				.satisfies(m -> assertThat(m.found()).isEqualTo("5 dni"));
		assertThat(guard.check("Gwarancja obowiązuje 25 miesięcy.", r, BUSINESS)).hasSize(1);
		assertThat(guard.check("Od zakupu minęły 3 dni.", r, BUSINESS)).isEmpty();
	}
}
