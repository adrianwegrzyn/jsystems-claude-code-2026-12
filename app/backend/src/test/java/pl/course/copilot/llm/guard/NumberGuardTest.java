package pl.course.copilot.llm.guard;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.common.RuleResult;

class NumberGuardTest {

	private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 7, 1);

	private final NumberGuard guard = new NumberGuard();

	/** R3 purchase 2026-06-16 (ISO), 15 days; R4 limit 14; R5 purchase date in dd.mm.yyyy, 24 months. */
	private static List<RuleResult> rules() {
		return List.of(
				rule(RuleId.R3, RuleOutcome.SPELNIONA,
						"dni od zakupu", "15", "data zakupu", "2026-06-16", "data biznesowa", "2026-07-01"),
				rule(RuleId.R4, RuleOutcome.SPELNIONA, "dni od zakupu", "15", "limit", "14"),
				rule(RuleId.R5, RuleOutcome.SPELNIONA, "data zakupu", "16.06.2026", "limit", "24 mies."));
	}

	private static RuleResult rule(RuleId id, RuleOutcome outcome, String... kv) {
		LinkedHashMap<String, String> inputs = new LinkedHashMap<>();
		for (int i = 0; i < kv.length; i += 2) {
			inputs.put(kv[i], kv[i + 1]);
		}
		return new RuleResult(id, id.labelPl(), outcome, inputs, "test");
	}

	private List<NumberMismatch> check(String text) {
		return guard.check(text, rules(), BUSINESS_DATE);
	}

	@Test
	void matchingDayCountIsAccepted() {
		assertThat(check("Zakup miał miejsce 15 dni temu.")).isEmpty();
	}

	@Test
	void wrongDayCountIsReportedWithNoteText() {
		List<NumberMismatch> found = check("Od zakupu minęło 16 dni.");

		assertThat(found).hasSize(1);
		NumberMismatch m = found.get(0);
		assertThat(m.kind()).isEqualTo(NumberMismatch.Kind.DAYS);
		assertThat(m.found()).isEqualTo("16 dni");
		assertThat(m.rule()).isEqualTo(RuleId.R3);
		assertThat(m.expected()).isEqualTo("15");
		assertThat(m.toNotePl()).isEqualTo("Uwaga: wartość 16 dni różni się od wyniku reguły R3 (15).");
	}

	@Test
	void fourteenDaysIsAcceptedBecauseItIsTheR4Limit() {
		assertThat(check("Okno zwrotu wynosi 14 dni.")).isEmpty();
	}

	@Test
	void singularDzienIsDetected() {
		List<NumberMismatch> found = check("Minął 1 dzień od zakupu.");

		assertThat(found).hasSize(1);
		assertThat(found.get(0).kind()).isEqualTo(NumberMismatch.Kind.DAYS);
		assertThat(found.get(0).found()).isEqualTo("1 dzień");
	}

	@Test
	void genitiveAndPluralDayFormsAreDetected() {
		assertThat(check("Po 17 dnia od zakupu.")).hasSize(1);
		assertThat(check("Po 17 dni od zakupu.")).hasSize(1);
	}

	@Test
	void isoDateEqualToPurchaseDateIsAccepted() {
		assertThat(check("Zakupiono 2026-06-16.")).isEmpty();
	}

	@Test
	void wrongIsoDateIsReportedAgainstPurchaseDate() {
		List<NumberMismatch> found = check("Zakupiono 2026-06-17.");

		assertThat(found).hasSize(1);
		assertThat(found.get(0).kind()).isEqualTo(NumberMismatch.Kind.DATE);
		assertThat(found.get(0).found()).isEqualTo("2026-06-17");
		assertThat(found.get(0).rule()).isEqualTo(RuleId.R3);
		assertThat(found.get(0).expected()).isEqualTo("2026-06-16");
	}

	@Test
	void dottedDateIsParsedAndComparedAsARealDate() {
		// 16.06.2026 (R5, dd.mm.yyyy) is the same day as 2026-06-16 (R3, ISO)
		assertThat(check("Zakup: 16.06.2026.")).isEmpty();
		assertThat(check("Zakup: 2026-06-16.")).isEmpty();

		List<NumberMismatch> found = check("Zakup: 17.06.2026.");
		assertThat(found).hasSize(1);
		assertThat(found.get(0).kind()).isEqualTo(NumberMismatch.Kind.DATE);
		assertThat(found.get(0).found()).isEqualTo("17.06.2026");
	}

	@Test
	void businessDateIsAllowed() {
		assertThat(check("Dzisiaj jest 2026-07-01.")).isEmpty();
	}

	@Test
	void twentyFourMonthsIsAccepted() {
		assertThat(check("Gwarancja obowiązuje 24 miesiące.")).isEmpty();
	}

	@Test
	void wrongMonthCountIsReportedAgainstR5() {
		List<NumberMismatch> found = check("Gwarancja obowiązuje 25 miesięcy.");

		assertThat(found).hasSize(1);
		assertThat(found.get(0).kind()).isEqualTo(NumberMismatch.Kind.MONTHS);
		assertThat(found.get(0).rule()).isEqualTo(RuleId.R5);
		assertThat(found.get(0).expected()).isEqualTo("24");
	}

	@Test
	void nonCountNumbersAreIgnored() {
		assertThat(check("Zamówienie nr 9, 3 sztuki, kod 1234.")).isEmpty();
	}

	@Test
	void textWithoutRulesReportsEveryDayCount() {
		List<NumberMismatch> found = guard.check("Minęło 3 dni.", List.of(), BUSINESS_DATE);

		assertThat(found).hasSize(1);
		assertThat(found.get(0).found()).isEqualTo("3 dni");
	}
}
