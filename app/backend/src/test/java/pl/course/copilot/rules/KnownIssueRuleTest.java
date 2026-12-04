package pl.course.copilot.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static pl.course.copilot.rules.RuleFixtures.*;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.OrderVerification;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.common.RuleResult;

class KnownIssueRuleTest {

	private static RuleResult r6(String purchase, long id, String name) {
		return rule(engine().evaluate(complaint(ReasonCategory.BATTERY_ISSUE, purchase, id, name)), RuleId.R6);
	}

	@Test
	void nexonX15BatchBoundaries() {
		assertThat(r6("2025-09-30", 1, "Nexon X15").result()).isEqualTo(RuleOutcome.BRAK_ZNANEGO_PROBLEMU);
		assertThat(r6("2025-10-01", 1, "Nexon X15").result()).isEqualTo(RuleOutcome.KWALIFIKUJE_SIE);
		assertThat(r6("2026-06-30", 1, "Nexon X15").result()).isEqualTo(RuleOutcome.KWALIFIKUJE_SIE);
	}

	@Test
	void sonicWaveBatchBoundaries() {
		assertThat(r6("2024-10-31", 9, "SonicWave ANC 700").result()).isEqualTo(RuleOutcome.KWALIFIKUJE_SIE);
		assertThat(r6("2024-11-01", 9, "SonicWave ANC 700").result()).isEqualTo(RuleOutcome.BRAK_ZNANEGO_PROBLEMU);
	}

	@Test
	void qualifyingResultShowsTheVerbatimQuoteAndBatch() {
		var r = r6("2026-01-15", 1, "Nexon X15");
		assertThat(r.inputs().keySet()).containsExactly("produkt", "plik karty", "okres partii", "data zakupu", "treść wpisu");
		assertThat(r.inputs()).containsEntry("plik karty", "nexon-x15.md");
		assertThat(r.inputs().get("treść wpisu")).contains("kwalifikuja sie do wymiany baterii");
	}

	@Test
	void outsideBatchStillNamesThePeriod() {
		var r = r6("2025-09-30", 1, "Nexon X15");
		assertThat(r.inputs()).containsKey("okres partii");
		assertThat(r.explanationPl()).contains("poza okresem partii");
	}

	@Test
	void doesNotQualifyEntry() {
		assertThat(r6("2026-01-15", 8, "Aurix View 27Q").result()).isEqualTo(RuleOutcome.NIE_KWALIFIKUJE_SIE);
	}

	@Test
	void noneEntry() {
		var r = r6("2026-01-15", 12, "Nexon X15 Creator");
		assertThat(r.result()).isEqualTo(RuleOutcome.BRAK_ZNANEGO_PROBLEMU);
		assertThat(r.inputs()).doesNotContainKey("okres partii");
	}

	@Test
	void productWithoutCard() {
		assertThat(r6("2026-01-15", 60, "SonicWave Edge 4").result()).isEqualTo(RuleOutcome.BRAK_KARTY_PRODUKTU);
	}

	@Test
	void noEffectiveProduct() {
		var in = new RuleInput(CaseType.COMPLAINT, ReasonCategory.BATTERY_ISSUE, OrderVerification.NOT_FOUND, null,
				LocalDate.parse("2026-01-15"), "FORM", null, null, "X", BUSINESS);
		assertThat(outcome(in, RuleId.R6)).isEqualTo(RuleOutcome.BRAK_DANYCH);
	}

	@Test
	void returnIsNotApplicable() {
		assertThat(outcome(returnCase(ReasonCategory.CHANGED_MIND, "2026-06-20", BUSINESS), RuleId.R6))
				.isEqualTo(RuleOutcome.NIE_DOTYCZY);
	}

	@Test
	void unknownPurchaseDateWithBatchLimitedEntryIsMissingData() {
		var in = new RuleInput(CaseType.COMPLAINT, ReasonCategory.BATTERY_ISSUE, OrderVerification.NOT_FOUND, null,
				null, "FORM", 1L, "Nexon X15", "X", BUSINESS);
		assertThat(outcome(in, RuleId.R6)).isEqualTo(RuleOutcome.BRAK_DANYCH);
	}
}
