package pl.course.copilot.llm.agent;

import java.time.LocalDate;
import java.util.List;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.OrderVerification;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleResult;
import pl.course.copilot.sampledata.HistoryEntry;
import pl.course.copilot.sampledata.OrderLookupResponse;

/**
 * Everything the AGENT stage reads. {@code judgments} may be empty (JEV failed); {@code order} is null when the order
 * is not verified; {@code image} may be null.
 */
public record AgentCaseInput(
		String caseId,
		CaseType caseType,
		ReasonCategory reasonCategory,
		String formOrderNumber,
		String formModelName,
		String customerDescription,
		OrderVerification orderVerification,
		OrderLookupResponse.OrderSummary order,
		ImageDescription image,
		List<RuleResult> rules,
		List<Judgment> judgments,
		Proposal proposal,
		List<HistoryEntry> history,
		LocalDate businessDate) {
}
