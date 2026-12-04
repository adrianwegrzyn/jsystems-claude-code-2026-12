package pl.course.copilot.cases.view;

import java.util.List;

import pl.course.copilot.cases.persistence.Difference;
import pl.course.copilot.cases.persistence.MessageKind;
import pl.course.copilot.cases.persistence.MessageRole;
import pl.course.copilot.cases.persistence.MessageStatus;
import pl.course.copilot.common.AppliedThresholds;
import pl.course.copilot.common.CaseStatus;
import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.DecisionSource;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.OrderVerification;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleResult;
import pl.course.copilot.common.Stage;
import pl.course.copilot.common.StageStatus;
import pl.course.copilot.sampledata.OrderLookupResponse;
import tools.jackson.databind.JsonNode;

/** Everything needed to restore a case page (ADR-001 section 4, AC-37). Timestamps are ISO-8601 UTC text. */
public record CaseView(
		long id,
		CaseStatus status,
		CaseType type,
		ReasonCategory reasonCategory,
		JsonNode form,
		OrderVerification orderVerification,
		OrderLookupResponse.OrderSummary order,
		List<Difference> differences,
		ImageView imageDescription,
		String imageUrl,
		List<RuleResult> rules,
		List<Judgment> judgments,
		AppliedThresholds appliedThresholds,
		ProposalView proposal,
		List<StageView> stages,
		Stage failedStage,
		List<MessageView> messages,
		FinalDecisionView finalDecision,
		String createdAt,
		String updatedAt) {

	/** Return-only ({@code resellable}) and complaint-only ({@code damageType}, causes) fields are null otherwise. */
	public record ImageView(String text, ImageDescription.SignsOfUse signsOfUse, Boolean resellable, String damageType,
			List<ImageDescription.PlausibleCause> plausibleCauses) {
	}

	public record ProposalView(Decision decision, NextStep nextStep, String reasonLine, boolean decidedByHardRule,
			Conflict conflict, boolean injectionDetected) {
	}

	/** {@code aiSide} is the J3 value when present, {@code otherSide} the proposal reason line. */
	public record Conflict(boolean present, String aiSide, String otherSide) {
	}

	public record StageView(Stage stage, StageStatus status, int attempt, StageError error) {
	}

	public record StageError(String code, Integer httpStatus) {
	}

	public record MessageView(long id, MessageRole role, MessageKind kind, String content, MessageStatus status,
			String createdAt) {
	}

	public record FinalDecisionView(Decision decision, DecisionSource source, String justification,
			Boolean differsFromProposal, String decidedAt) {
	}
}
