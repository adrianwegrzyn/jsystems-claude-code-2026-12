package pl.course.copilot.common;

/** Next step of a proposal; {@link #strictness()} orders them for "stricter" comparisons, ADR-003 section 3.5. */
public enum NextStep {
	READY("Propozycja gotowa", 0),
	NEEDS_REVIEW("Wymaga weryfikacji", 2),
	ASK_CUSTOMER("Dopytaj klienta", 1);

	private final String labelPl;
	private final int strictness;

	NextStep(String labelPl, int strictness) {
		this.labelPl = labelPl;
		this.strictness = strictness;
	}

	public String code() {
		return name();
	}

	public String labelPl() {
		return labelPl;
	}

	/** READY 0, ASK_CUSTOMER 1, NEEDS_REVIEW 2. */
	public int strictness() {
		return strictness;
	}
}
