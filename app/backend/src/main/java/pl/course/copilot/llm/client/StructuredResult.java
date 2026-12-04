package pl.course.copilot.llm.client;

/** Parsed structured output plus call metadata. Cost is null when the provider did not report it. */
public record StructuredResult<T>(T value, String model, long latencyMs, long promptTokens, long completionTokens,
		Double cost) {
}
