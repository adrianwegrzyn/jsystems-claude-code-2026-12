package pl.course.copilot.cases.persistence;

import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** ISO-8601 UTC timestamps with exactly three fraction digits (ADR-004 section 3.3). */
final class Timestamps {

	private static final DateTimeFormatter FORMAT = DateTimeFormatter
			.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

	private Timestamps() {
	}

	static String now(Clock clock) {
		return FORMAT.format(clock.instant());
	}
}
