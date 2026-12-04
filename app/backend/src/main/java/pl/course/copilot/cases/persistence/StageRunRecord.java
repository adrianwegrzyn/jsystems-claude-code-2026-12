package pl.course.copilot.cases.persistence;

import pl.course.copilot.common.Stage;
import pl.course.copilot.common.StageStatus;

/** One {@code stage_runs} row. {@code errorCode} is the stored code text ({@code ErrorCode} name). */
public record StageRunRecord(
		long id,
		long caseId,
		Stage stage,
		int attempt,
		StageStatus status,
		String startedAt,
		String finishedAt,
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
