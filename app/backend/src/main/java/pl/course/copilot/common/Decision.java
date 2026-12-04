package pl.course.copilot.common;

/** Final or proposed decision, ADR-001 section 4. */
public enum Decision {
	ACCEPTED("Uznana"),
	REJECTED("Odrzucona"),
	PARTIAL_REFUND("Częściowy zwrot");

	private final String labelPl;

	Decision(String labelPl) {
		this.labelPl = labelPl;
	}

	public String code() {
		return name();
	}

	public String labelPl() {
		return labelPl;
	}
}
