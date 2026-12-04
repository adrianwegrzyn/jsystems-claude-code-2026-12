package pl.course.copilot.llm.client;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record JevResponse(Map<String, JevAnswer> answers, String id, String model, String provider, Usage usage) {

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Usage(Double cost, @JsonProperty("input_tokens") Long inputTokens,
			@JsonProperty("output_tokens") Long outputTokens) {
	}
}
