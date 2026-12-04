package pl.course.copilot.analytics.period;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.analytics.period.PeriodCatalogue.NamedPeriod;

/** ADR-006 3.1 PeriodCatalogue definitions and the D-006-2 date arithmetic. */
class PeriodCatalogueTest {

	private final PeriodCatalogue catalogue = new PeriodCatalogue();

	@Test
	void businessDateJuly1ProducesQ2AndTheLast30Days() {
		assertThat(catalogue.forBusinessDate(LocalDate.of(2026, 7, 1))).containsExactly(
				new NamedPeriod("ostatnie 30 dni", LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30)),
				new NamedPeriod("ostatni kwartał", LocalDate.of(2026, 4, 1), LocalDate.of(2026, 6, 30)),
				new NamedPeriod("ostatnie 12 miesięcy", LocalDate.of(2025, 7, 1), LocalDate.of(2026, 6, 30)),
				new NamedPeriod("bieżący rok", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 30)));
	}

	@Test
	void businessDateJanuary15ProducesQ4OfPreviousYear() {
		List<NamedPeriod> periods = catalogue.forBusinessDate(LocalDate.of(2026, 1, 15));
		assertThat(periods.get(0)).isEqualTo(
				new NamedPeriod("ostatnie 30 dni", LocalDate.of(2025, 12, 16), LocalDate.of(2026, 1, 14)));
		assertThat(periods.get(1)).isEqualTo(
				new NamedPeriod("ostatni kwartał", LocalDate.of(2025, 10, 1), LocalDate.of(2025, 12, 31)));
		assertThat(periods.get(3)).isEqualTo(
				new NamedPeriod("bieżący rok", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 14)));
	}

	@Test
	void businessDateMarch31StillUsesQ4BecauseQ1IsNotCompleteYet() {
		assertThat(catalogue.forBusinessDate(LocalDate.of(2026, 3, 31)).get(1)).isEqualTo(
				new NamedPeriod("ostatni kwartał", LocalDate.of(2025, 10, 1), LocalDate.of(2025, 12, 31)));
	}

	@Test
	void businessDateApril1UsesTheQ1WhichEndedTheDayBefore() {
		assertThat(catalogue.forBusinessDate(LocalDate.of(2026, 4, 1)).get(1)).isEqualTo(
				new NamedPeriod("ostatni kwartał", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 31)));
	}

	@Test
	void leapYearLast30DaysStartsOnJanuary31() {
		assertThat(catalogue.forBusinessDate(LocalDate.of(2028, 3, 1)).get(0)).isEqualTo(
				new NamedPeriod("ostatnie 30 dni", LocalDate.of(2028, 1, 31), LocalDate.of(2028, 2, 29)));
	}

	@Test
	void promptTextRendersLiteralDateRangeLines() {
		String text = catalogue.promptText(LocalDate.of(2026, 7, 1));
		assertThat(text.lines().toList()).containsExactly(
				"ostatnie 30 dni: 2026-06-01 … 2026-06-30",
				"ostatni kwartał: 2026-04-01 … 2026-06-30",
				"ostatnie 12 miesięcy: 2025-07-01 … 2026-06-30",
				"bieżący rok: 2026-01-01 … 2026-06-30");
	}
}
