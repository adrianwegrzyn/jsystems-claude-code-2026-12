package pl.course.copilot.common;

import java.util.Arrays;

/** Equipment category; {@code sampleValue} is the value of {@code products.category}. */
public enum EquipmentCategory {
	LAPTOP("laptop", "laptop"),
	MONITOR("monitor", "monitor"),
	ROUTER("router", "router"),
	SMARTPHONE("smartphone", "smartfon"),
	SMARTWATCH("smartwatch", "smartwatch"),
	TABLET("tablet", "tablet"),
	HEADPHONES("headphones", "słuchawki");

	private final String sampleValue;
	private final String labelPl;

	EquipmentCategory(String sampleValue, String labelPl) {
		this.sampleValue = sampleValue;
		this.labelPl = labelPl;
	}

	public String code() {
		return name();
	}

	public String sampleValue() {
		return sampleValue;
	}

	public String labelPl() {
		return labelPl;
	}

	public static EquipmentCategory fromSampleValue(String value) {
		return Arrays.stream(values())
				.filter(c -> c.sampleValue.equals(value))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException("Unknown equipment category sample value: " + value));
	}
}
