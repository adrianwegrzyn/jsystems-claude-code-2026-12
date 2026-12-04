package pl.course.copilot.common;

/** Who made the final decision. */
public enum DecisionSource {
	AI("AI"),
	HUMAN("Konsultant");

	private final String labelPl;

	DecisionSource(String labelPl) {
		this.labelPl = labelPl;
	}

	public String code() {
		return name();
	}

	public String labelPl() {
		return labelPl;
	}
}
