package pl.course.copilot.cases.persistence;

import java.util.List;

import pl.course.copilot.common.AppliedThresholds;
import pl.course.copilot.common.CaseStatus;
import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.DecisionSource;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.OrderVerification;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleResult;
import pl.course.copilot.common.Stage;
import tools.jackson.databind.JsonNode;

/** One {@code cases} row with its JSON columns parsed. */
public record CaseRecord(
		long id,
		CaseStatus status,
		CaseType caseType,
		ReasonCategory reasonCategory,
		JsonNode form,
		OrderVerification orderVerification,
		String orderNumberEntered,
		Long orderId,
		Long orderItemId,
		Long customerId,
		Long productId,
		List<Difference> differences,
		String purchaseDateEffective,
		String businessDate,
		ImageDescription imageDescription,
		List<RuleResult> rules,
		List<Judgment> judgments,
		AppliedThresholds appliedThresholds,
		Proposal proposal,
		Decision proposedDecision,
		NextStep nextStep,
		JsonNode agentOutput,
		boolean injectionDetected,
		Stage failedStage,
		FinalDecisionRecord finalDecision,
		String createdAt,
		String updatedAt) {

	/** The saved final decision; {@code differsFromProposal} is null when there was no proposal. */
	public record FinalDecisionRecord(Decision decision, DecisionSource source, String justification,
			Boolean differsFromProposal, String decidedAt) {
	}
}
