package pl.course.copilot.common;

import java.util.Arrays;
import java.util.List;

/** Reason category per case type with the value used in the sample data, ADR-001 section 4. */
public enum ReasonCategory {
	CHANGED_MIND(CaseType.RETURN, "Zmiana decyzji", "changed mind"),
	NOT_AS_EXPECTED(CaseType.RETURN, "Nie spełnia oczekiwań", "does not meet expectations"),
	WRONG_ITEM_DELIVERED(CaseType.RETURN, "Dostarczono niewłaściwy produkt", "wrong item delivered"),
	BATTERY_ISSUE(CaseType.COMPLAINT, "Problem z baterią", "battery issue"),
	CONNECTIVITY_ISSUES(CaseType.COMPLAINT, "Problemy z łącznością", "connectivity issues"),
	DAMAGED_IN_TRANSPORT(CaseType.COMPLAINT, "Uszkodzenie w transporcie", "damaged in transport"),
	MANUFACTURING_DEFECT(CaseType.COMPLAINT, "Wada fabryczna", "manufacturing defect"),
	PERFORMANCE_ISSUES(CaseType.COMPLAINT, "Problemy z wydajnością", "performance issues"),
	SCREEN_DEFECT(CaseType.COMPLAINT, "Wada ekranu", "screen defect");

	private final CaseType type;
	private final String labelPl;
	private final String sampleValue;

	ReasonCategory(CaseType type, String labelPl, String sampleValue) {
		this.type = type;
		this.labelPl = labelPl;
		this.sampleValue = sampleValue;
	}

	public String code() {
		return name();
	}

	public CaseType type() {
		return type;
	}

	public String labelPl() {
		return labelPl;
	}

	public String sampleValue() {
		return sampleValue;
	}

	/** Maps a value from the sample data; an unknown value is an error. */
	public static ReasonCategory fromSampleValue(String value) {
		return Arrays.stream(values())
				.filter(c -> c.sampleValue.equals(value))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Unknown reason category sample value: " + value));
	}

	/** Categories of one case type, in declaration order. */
	public static List<ReasonCategory> forType(CaseType type) {
		return Arrays.stream(values()).filter(c -> c.type == type).toList();
	}
}
