package pl.course.copilot.common;

/** Rule result values, ADR-003 section 4. */
public enum RuleOutcome {
	SPELNIONA("spełniona"),
	NIESPELNIONA("niespełniona"),
	NIE_DOTYCZY("nie dotyczy"),
	BRAK_DANYCH("brak danych"),
	KWALIFIKUJE_SIE("kwalifikuje się"),
	NIE_KWALIFIKUJE_SIE("nie kwalifikuje się"),
	BRAK_ZNANEGO_PROBLEMU("brak znanego problemu"),
	BRAK_KARTY_PRODUKTU("brak karty produktu");

	private final String labelPl;

	RuleOutcome(String labelPl) {
		this.labelPl = labelPl;
	}

	public String code() {
		return name();
	}

	public String labelPl() {
		return labelPl;
	}
}
