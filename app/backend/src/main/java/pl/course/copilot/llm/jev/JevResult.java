package pl.course.copilot.llm.jev;

import java.util.List;

import pl.course.copilot.common.AppliedThresholds;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.llm.client.JevResponse;

/** Validated judgments J1-J4 with the thresholds in force and the raw answers for {@code stage_runs}. */
public record JevResult(List<Judgment> judgments, AppliedThresholds thresholds, String rawAnswersJson, String model,
		long latencyMs, JevResponse.Usage usage) {
}
