package pl.course.copilot.common;

/** Jev judgments, PRD section 11.3. */
public enum JudgmentId {
	J1("Zgodność ze znanym problemem"),
	J2("Uszkodzenie lub ślady użytkowania przez klienta"),
	J3("Rekomendowana decyzja"),
	J4("Następny krok");

	private final String labelPl;

	JudgmentId(String labelPl) {
		this.labelPl = labelPl;
	}

	public String code() {
		return name();
	}

	public String labelPl() {
		return labelPl;
	}
}
