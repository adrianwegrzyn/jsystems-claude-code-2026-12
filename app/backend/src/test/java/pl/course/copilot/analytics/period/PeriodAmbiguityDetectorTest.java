package pl.course.copilot.analytics.period;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** ADR-006 3.1 and AC-53: vague period terms are ambiguous unless an explicit period is present. */
class PeriodAmbiguityDetectorTest {

	private static final LocalDate MID_DECEMBER = LocalDate.of(2026, 12, 15);
	private static final LocalDate MID_YEAR = LocalDate.of(2026, 7, 1);

	private final PeriodAmbiguityDetector detector = new PeriodAmbiguityDetector();

	@ParameterizedTest
	@ValueSource(strings = {
			"Ile reklamacji było ostatnio?",
			"Ile zwrotów było niedawno?",
			"Ile zwrotów było ostatnimi czasy?",
			"Ile reklamacji w ostatnim czasie?",
			"Ile zwrotów było jakiś czas temu?"})
	void vagueTermsAreAmbiguousOnAnyBusinessDate(String message) {
		assertThat(detector.isAmbiguous(message, MID_YEAR)).isTrue();
		assertThat(detector.isAmbiguous(message, MID_DECEMBER)).isTrue();
	}

	@ParameterizedTest
	@CsvSource({
			"Ile reklamacji w tym roku?, 2026-12-15",
			"Ile reklamacji w tym roku?, 2026-01-31",
			"Ile reklamacji w zeszłym roku?, 2026-12-15"})
	void currentOrPreviousYearIsAmbiguousInTheDecemberJanuaryWindow(String message, LocalDate businessDate) {
		assertThat(detector.isAmbiguous(message, businessDate)).isTrue();
	}

	@ParameterizedTest
	@CsvSource({
			"Ile reklamacji w tym roku?, 2026-07-01",
			"Ile reklamacji w tym roku?, 2026-02-01"})
	void currentYearOutsideTheWindowIsNotAmbiguous(String message, LocalDate businessDate) {
		assertThat(detector.isAmbiguous(message, businessDate)).isFalse();
	}

	@Test
	void vagueTermWithExplicitMonthAndYearIsNotAmbiguous() {
		assertThat(detector.isAmbiguous("Ile zwrotów było ostatnio w marcu 2026?", MID_DECEMBER)).isFalse();
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"NIEDAWNO ile było zwrotów?",
			"niedawno ile było zwrotów?"})
	void vagueTermMatchingIsCaseInsensitive(String message) {
		assertThat(detector.isAmbiguous(message, MID_YEAR)).isTrue();
	}

	@Test
	void messageWithoutAnyPeriodIsNotAmbiguous() {
		assertThat(detector.isAmbiguous("Ile zwrotów Nexon X15 zaakceptowano?", MID_YEAR)).isFalse();
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"Ile zwrotów było ostatnio 2026-03-10?",
			"Ile zwrotów było ostatnio w marcu?",
			"Ile zwrotów było ostatnio w marca?",
			"Ile zwrotów było ostatnio w marcu 2026?",
			"Ile zwrotów było ostatnio w 2026?",
			"Ile zwrotów było ostatnio w ostatnich 3 miesiącach?",
			"Ile zwrotów było ostatnio w ostatnie 30 dni?",
			"Ile zwrotów było ostatnio w ostatnich 2 tygodniach?",
			"Ile zwrotów było ostatnio w ostatnim kwartale?",
			"Ile zwrotów było ostatnio w poprzednim kwartale?",
			"Ile zwrotów było ostatnio w 2 kwartale?",
			"Ile zwrotów było ostatnio w II kwartale?"})
	void vagueTermWithExplicitPeriodIsNotAmbiguous(String message) {
		assertThat(detector.isAmbiguous(message, MID_DECEMBER)).isFalse();
	}

	@Test
	void quickRepliesAreTheThreeLabelsOfSection31() {
		assertThat(detector.quickReplies()).isEqualTo(
				List.of("ostatnie 30 dni", "ostatni kwartał", "ostatnie 12 miesięcy"));
	}
}
