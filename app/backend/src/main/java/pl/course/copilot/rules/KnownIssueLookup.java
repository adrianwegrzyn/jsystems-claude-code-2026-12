package pl.course.copilot.rules;

/**
 * Answer of {@link KnownIssueCatalogue#lookup}. {@code entry} is null only for {@link Status#NO_CARD}.
 * {@code NONE} and {@code OUTSIDE_BATCH} both mean "no known issue applies"; they differ only so that
 * R6 can show why.
 */
public record KnownIssueLookup(Status status, KnownIssueEntry entry) {

	public enum Status {
		/** The product has no card. */
		NO_CARD,
		/** The card lists no known issue. */
		NONE,
		/** The card has a batch-limited issue and the purchase date lies outside the period. */
		OUTSIDE_BATCH,
		/** The card has a batch-limited issue and the purchase date is unknown. */
		DATE_MISSING,
		/** The entry (QUALIFIES or DOES_NOT_QUALIFY) applies. */
		APPLIES
	}

	static KnownIssueLookup noCard() {
		return new KnownIssueLookup(Status.NO_CARD, null);
	}
}
