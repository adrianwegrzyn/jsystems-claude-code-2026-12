package pl.course.copilot.common;

import java.util.LinkedHashMap;

/** Result of one rule; {@code inputs} keeps insertion order (Polish label to display string). */
public record RuleResult(
		RuleId id,
		String namePl,
		RuleOutcome result,
		LinkedHashMap<String, String> inputs,
		String explanationPl) {
}
