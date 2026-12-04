package pl.course.copilot.llm.client;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

/** A Decisions API question: {@code noul} (probability of true) or {@code choice} (criteria keyed by choice). */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record JevQuestion(String type, String instructions, Map<String, String> criteria) {

	public static JevQuestion noul(String instructions) {
		return new JevQuestion("noul", instructions, null);
	}

	public static JevQuestion choice(String instructions, Map<String, String> criteria) {
		return new JevQuestion("choice", instructions, criteria);
	}
}
