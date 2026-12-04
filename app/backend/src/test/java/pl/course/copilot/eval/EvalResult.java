package pl.course.copilot.eval;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import pl.course.copilot.common.Decision;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.NextStep;

/**
 * Result of one case (ADR-008 4). {@code costUsd} is null when no stage reported a cost; {@code failure} is
 * "STAGE: CODE" (or "SUBMIT: ...") when the pipeline failed, and then the case counts as a disagreement.
 */
public record EvalResult(
		String caseId,
		String title,
		Gate gate,
		LabelSource labelSource,
		String formType,
		String reasonCategory,
		LocalDate businessDate,
		Decision expectedDecision,
		NextStep expectedNextStep,
		Decision actualDecision,
		NextStep actualNextStep,
		String reasonCode,
		boolean decisionAgrees,
		boolean nextStepAgrees,
		boolean hardRuleContradiction,
		List<Judgment> judgments,
		Map<String, Long> stageLatenciesMs,
		Double costUsd,
		Long proposalLatencyMs,
		String failure) {
}
