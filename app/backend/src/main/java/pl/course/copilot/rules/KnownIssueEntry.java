package pl.course.copilot.rules;

import java.time.LocalDate;
import java.util.List;

import pl.course.copilot.common.ReasonCategory;

/**
 * One record of {@code known-issues.yaml}. {@code batchFrom} and {@code batchTo} are inclusive and optional;
 * {@code relatedReasonCategories} is informational only.
 */
public record KnownIssueEntry(
		long productId,
		String cardFile,
		KnownIssueClassification classification,
		String quote,
		LocalDate batchFrom,
		LocalDate batchTo,
		List<ReasonCategory> relatedReasonCategories,
		String note) {

	public boolean hasBatchLimit() {
		return batchFrom != null || batchTo != null;
	}

	/** True when there is no batch limit or the date lies in the inclusive period. */
	public boolean batchContains(LocalDate date) {
		return (batchFrom == null || !date.isBefore(batchFrom)) && (batchTo == null || !date.isAfter(batchTo));
	}
}
