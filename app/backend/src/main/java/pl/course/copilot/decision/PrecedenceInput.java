package pl.course.copilot.decision;

import java.util.List;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleResult;

/**
 * Everything {@link DecisionPrecedence#decide} may look at. There is deliberately no customer history
 * component (PRD 8, ADR-003 3.5) and no threshold policy: each judgment carries its own threshold and
 * low-confidence mark.
 *
 * @param judgments the four judgments, or null/empty when the JEV stage produced none
 * @param image     the image description, or null
 * @throws IllegalArgumentException for a null case type, a null rules list or a null element (programming errors)
 */
public record PrecedenceInput(
		CaseType caseType,
		ReasonCategory reasonCategory,
		List<RuleResult> rules,
		List<Judgment> judgments,
		ImageDescription image,
		boolean injectionDetected,
		boolean modelStageFailed) {

	public PrecedenceInput {
		if (caseType == null) {
			throw new IllegalArgumentException("caseType must not be null");
		}
		if (rules == null) {
			throw new IllegalArgumentException("rules must not be null (pass the seven RuleEngine results)");
		}
		for (RuleResult r : rules) {
			if (r == null || r.id() == null || r.result() == null) {
				throw new IllegalArgumentException("rules must not contain null results, ids or outcomes");
			}
		}
		rules = List.copyOf(rules);
		if (judgments != null) {
			for (Judgment j : judgments) {
				if (j == null || j.id() == null) {
					throw new IllegalArgumentException("judgments must not contain null entries or ids");
				}
			}
			judgments = List.copyOf(judgments);
		}
	}
}
