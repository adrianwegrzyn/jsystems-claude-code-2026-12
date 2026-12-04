package pl.course.copilot.cases.persistence;

import java.util.List;

import pl.course.copilot.common.AppliedThresholds;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.common.RuleResult;

/**
 * Output of one pipeline stage, saved before the next stage starts. {@code proposal} may be null; when
 * set it replaces the stored proposal, the proposed decision, the next step and the injection flag.
 */
public sealed interface StageOutput {

	record ImageOutput(ImageDescription description) implements StageOutput {
	}

	record RulesOutput(List<RuleResult> rules, Proposal proposal) implements StageOutput {
	}

	record JevOutput(List<Judgment> judgments, AppliedThresholds thresholds, Proposal proposal)
			implements StageOutput {
	}

	/** {@code agentOutput} is any JSON-serialisable document. */
	record AgentOutput(Object agentOutput, Proposal proposal) implements StageOutput {
	}
}
