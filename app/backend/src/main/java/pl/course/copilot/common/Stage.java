package pl.course.copilot.common;

/** Pipeline stage, in execution order. */
public enum Stage {
	IMAGE("Analiza zdjęcia"),
	RULES("Reguły"),
	JEV("Model decyzyjny"),
	AGENT("Propozycja agenta");

	private final String labelPl;

	Stage(String labelPl) {
		this.labelPl = labelPl;
	}

	public String code() {
		return name();
	}

	public String labelPl() {
		return labelPl;
	}
}
