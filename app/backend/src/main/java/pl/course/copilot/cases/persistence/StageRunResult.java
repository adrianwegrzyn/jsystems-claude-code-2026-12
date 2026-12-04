package pl.course.copilot.cases.persistence;

import pl.course.copilot.common.StageStatus;

/** What is recorded when a stage run ends; every field except {@code status} may be null. */
public record StageRunResult(
		StageStatus status,
		String modelId,
		Long latencyMs,
		Integer httpStatus,
		String errorCode,
		String errorMessage,
		Long inputTokens,
		Long outputTokens,
		Double costUsd,
		String rawResponseJson) {
}
