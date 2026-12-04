package pl.course.copilot.analytics.period;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Named periods of ADR-006 3.1, computed from the business date (D-006-2). Every range is inclusive and ends
 * no later than the day before the business date, so the model never does date arithmetic itself.
 */
public final class PeriodCatalogue {

	public record NamedPeriod(String label, LocalDate from, LocalDate to) {
	}

	public List<NamedPeriod> forBusinessDate(LocalDate businessDate) {
		Objects.requireNonNull(businessDate, "businessDate");
		LocalDate yesterday = businessDate.minusDays(1);
		LocalDate quarterEnd = lastCompleteQuarterEnd(businessDate);
		return List.of(
				new NamedPeriod("ostatnie 30 dni", businessDate.minusDays(30), yesterday),
				new NamedPeriod("ostatni kwartał", quarterEnd.withDayOfMonth(1).minusMonths(2), quarterEnd),
				new NamedPeriod("ostatnie 12 miesięcy", businessDate.minusMonths(12), yesterday),
				new NamedPeriod("bieżący rok", LocalDate.of(businessDate.getYear(), 1, 1), yesterday));
	}

	/** One literal line per period, for the analytics prompt: {@code label: from … to}. */
	public String promptText(LocalDate businessDate) {
		StringBuilder text = new StringBuilder();
		for (NamedPeriod period : forBusinessDate(businessDate)) {
			if (!text.isEmpty()) {
				text.append('\n');
			}
			text.append(period.label()).append(": ").append(period.from()).append(" … ").append(period.to());
		}
		return text.toString();
	}

	/**
	 * The last quarter that is complete before the business date. The quarter containing the day before D
	 * counts only when that day is its last day; otherwise the quarter before it is used.
	 */
	private static LocalDate lastCompleteQuarterEnd(LocalDate businessDate) {
		LocalDate yesterday = businessDate.minusDays(1);
		LocalDate quarterStart = LocalDate.of(yesterday.getYear(), ((yesterday.getMonthValue() - 1) / 3) * 3 + 1, 1);
		LocalDate quarterEnd = quarterStart.plusMonths(3).minusDays(1);
		return yesterday.equals(quarterEnd) ? quarterEnd : quarterStart.minusDays(1);
	}
}
