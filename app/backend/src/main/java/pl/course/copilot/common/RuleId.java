package pl.course.copilot.common;

/** Rule identifiers with the Polish names of PRD section 11.2. */
public enum RuleId {
	R1("Zamówienie istnieje"),
	R2("Status zamówienia"),
	R3("Dni od zakupu"),
	R4("Okno zwrotu (14 dni)"),
	R5("Gwarancja (24 mies.)"),
	R6("Znany problem z karty"),
	R7("Kategoria po stronie sklepu");

	private final String labelPl;

	RuleId(String labelPl) {
		this.labelPl = labelPl;
	}

	public String code() {
		return name();
	}

	public String labelPl() {
		return labelPl;
	}
}
