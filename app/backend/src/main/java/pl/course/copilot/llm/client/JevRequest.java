package pl.course.copilot.llm.client;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Decisions API request body (ADR-002 section 3.3). {@code state} is a string, object or array. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record JevRequest(
		String model,
		Object state,
		Map<String, JevQuestion> questions,
		Map<String, JevAsset> assets,
		@JsonProperty("session_id") String sessionId) {
}
