package pl.course.copilot.common;

/** Case type, ADR-001 section 4. */
public enum CaseType {
	RETURN("Zwrot"),
	COMPLAINT("Reklamacja");

	private final String labelPl;

	CaseType(String labelPl) {
		this.labelPl = labelPl;
	}

	public String code() {
		return name();
	}

	public String labelPl() {
		return labelPl;
	}
}
