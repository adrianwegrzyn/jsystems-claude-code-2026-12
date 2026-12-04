package pl.course.copilot.llm.client;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * One answer, discriminated by {@code type} (noul, choice, refusal, ...). Fields not used by the type are null.
 * Missing probabilities are legal in the API; rejecting them is the validator's job (ADR-002 section 3.3).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record JevAnswer(String type, Double noul, String choice, Double confidence,
		Map<String, Double> probabilities) {
}
