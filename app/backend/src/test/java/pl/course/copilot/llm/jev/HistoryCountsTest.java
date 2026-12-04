package pl.course.copilot.llm.jev;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.sampledata.HistoryEntry;

class HistoryCountsTest {

	private static final LocalDate BUSINESS = LocalDate.of(2026, 7, 1);

	private static HistoryEntry entry(String date, String type) {
		return new HistoryEntry(date, "Produkt", type, null, "HISTORICAL");
	}

	@Test
	void countsByTypeInsideTheWindow() {
		var counts = HistoryCounts.from(List.of(entry("2026-06-01", "complaint"), entry("2026-05-01", "complaint"),
				entry("2026-04-01", "return")), BUSINESS);
		assertThat(counts.complaints()).isEqualTo(2);
		assertThat(counts.returns()).isEqualTo(1);
	}

	@Test
	void cutOffIsTwentyFourMonthsBeforeTheBusinessDateInclusive() {
		var counts = HistoryCounts.from(List.of(entry("2024-07-01", "complaint"), entry("2024-06-30", "complaint")),
				BUSINESS);
		assertThat(counts.complaints()).isEqualTo(1);
	}

	@Test
	void entriesAfterTheBusinessDateAreIgnored() {
		var counts = HistoryCounts.from(List.of(entry("2026-07-02", "return"), entry("2026-07-01", "return")),
				BUSINESS);
		assertThat(counts.returns()).isEqualTo(1);
	}

	@Test
	void applicationCaseCodesAndTimestampsAreAccepted() {
		var counts = HistoryCounts.from(List.of(entry("2026-06-30T10:15:00Z", "RETURN"),
				entry("2026-06-29", "COMPLAINT")), BUSINESS);
		assertThat(counts.returns()).isEqualTo(1);
		assertThat(counts.complaints()).isEqualTo(1);
	}

	@Test
	void emptyHistoryGivesZeros() {
		var counts = HistoryCounts.from(List.of(), BUSINESS);
		assertThat(counts.complaints()).isZero();
		assertThat(counts.returns()).isZero();
	}
}
