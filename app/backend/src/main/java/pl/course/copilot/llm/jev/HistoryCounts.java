package pl.course.copilot.llm.jev;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

import pl.course.copilot.sampledata.HistoryEntry;

/**
 * Counts of earlier complaints and returns in the 24 months up to the business date. The cut-off is computed here;
 * only the counts go to Jev, never the dates.
 */
public record HistoryCounts(int complaints, int returns) {

	public static final int WINDOW_MONTHS = 24;

	public static HistoryCounts from(List<HistoryEntry> entries, LocalDate businessDate) {
		LocalDate cutoff = businessDate.minusMonths(WINDOW_MONTHS);
		int complaints = 0;
		int returns = 0;
		for (HistoryEntry e : entries) {
			LocalDate date = LocalDate.parse(e.date().trim().substring(0, 10));
			if (date.isBefore(cutoff) || date.isAfter(businessDate)) {
				continue;
			}
			String type = e.type().trim().toUpperCase(Locale.ROOT);
			if (type.equals("COMPLAINT")) {
				complaints++;
			}
			else if (type.equals("RETURN")) {
				returns++;
			}
		}
		return new HistoryCounts(complaints, returns);
	}
}
