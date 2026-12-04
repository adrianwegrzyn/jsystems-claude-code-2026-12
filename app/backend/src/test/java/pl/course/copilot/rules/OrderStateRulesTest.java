package pl.course.copilot.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static pl.course.copilot.rules.RuleFixtures.*;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.OrderVerification;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.sampledata.Product;

class OrderStateRulesTest {

	private static RuleInput verifiedWith(String status) {
		return verified(CaseType.RETURN, ReasonCategory.CHANGED_MIND, status, "2026-06-20", 1L, "Nexon X15", BUSINESS);
	}

	private static RuleInput unverified(OrderVerification v, String number) {
		return new RuleInput(CaseType.RETURN, ReasonCategory.CHANGED_MIND, v, null, LocalDate.parse("2026-06-25"),
				"FORM", null, null, number, BUSINESS);
	}

	@Test
	void completedOrder() {
		var all = engine().evaluate(verifiedWith("completed"));
		assertThat(rule(all, RuleId.R1).result()).isEqualTo(RuleOutcome.SPELNIONA);
		assertThat(rule(all, RuleId.R2).result()).isEqualTo(RuleOutcome.SPELNIONA);
	}

	@Test
	void cancelledOrder() {
		var r2 = rule(engine().evaluate(verifiedWith("cancelled")), RuleId.R2);
		assertThat(r2.result()).isEqualTo(RuleOutcome.NIESPELNIONA);
		assertThat(r2.explanationPl()).containsIgnoringCase("zamówienie anulowane");
	}

	@Test
	void pendingOrder() {
		var r2 = rule(engine().evaluate(verifiedWith("pending")), RuleId.R2);
		assertThat(r2.result()).isEqualTo(RuleOutcome.NIESPELNIONA);
		assertThat(r2.explanationPl()).containsIgnoringCase("zamówienie w realizacji");
	}

	@Test
	void orderNotFound() {
		var all = engine().evaluate(unverified(OrderVerification.NOT_FOUND, "ORD-999999"));
		assertThat(rule(all, RuleId.R1).result()).isEqualTo(RuleOutcome.NIESPELNIONA);
		assertThat(rule(all, RuleId.R1).inputs()).containsEntry("numer zamówienia", "ORD-999999");
		assertThat(rule(all, RuleId.R2).result()).isEqualTo(RuleOutcome.BRAK_DANYCH);
	}

	@Test
	void orderNotProvided() {
		var all = engine().evaluate(unverified(OrderVerification.NOT_PROVIDED, null));
		assertThat(rule(all, RuleId.R1).result()).isEqualTo(RuleOutcome.BRAK_DANYCH);
		assertThat(rule(all, RuleId.R2).result()).isEqualTo(RuleOutcome.BRAK_DANYCH);
	}

	@Test
	void formDateIsUsedOnlyWhenTheOrderIsNotVerified() {
		var form = rule(engine().evaluate(unverified(OrderVerification.NOT_FOUND, "X")), RuleId.R3);
		assertThat(form.inputs()).containsEntry("data zakupu", "2026-06-25").containsEntry("źródło daty zakupu", "formularz");
		var order = rule(engine().evaluate(verifiedWith("completed")), RuleId.R3);
		assertThat(order.inputs()).containsEntry("data zakupu", "2026-06-20").containsEntry("źródło daty zakupu", "zamówienie");
	}

	@Test
	void statusOfAnUnverifiedOrderIsIgnored() {
		var in = new RuleInput(CaseType.RETURN, ReasonCategory.CHANGED_MIND, OrderVerification.NOT_FOUND, "cancelled",
				null, "FORM", null, null, "X", BUSINESS);
		assertThat(outcome(in, RuleId.R2)).isEqualTo(RuleOutcome.BRAK_DANYCH);
	}

	@Test
	void effectiveProductFromTheFormModelName() {
		var products = List.of(new Product(1, "Nexon X15", "laptop", 1, "s"),
				new Product(12, "Nexon X15 Creator", "laptop", 1, "s"));
		assertThat(RuleInput.productByModelName("  nexon x15 ", products))
				.hasValueSatisfying(p -> assertThat(p.id()).isEqualTo(1));
		assertThat(RuleInput.productByModelName("Nexon", products)).isEmpty();
		assertThat(RuleInput.productByModelName(null, products)).isEmpty();
	}
}
