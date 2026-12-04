package pl.course.copilot.llm.jev;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleOutcome;

/**
 * The compact case summary Jev receives (PRD 11.3). {@code r6Outcome} and {@code r6Quote} are nullable; the
 * quote is sent only when R6 is "kwalifikuje się" or "nie kwalifikuje się", and the outcome itself never is.
 */
public record JevCaseSummary(
		CaseType caseType,
		ReasonCategory reasonCategory,
		String customerDescription,
		ImageDescription image,
		RuleOutcome r6Outcome,
		String r6Quote,
		HistoryCounts history) {

	/** J1 is meaningful only when R6 found a known issue entry (either classification). */
	public boolean j1Applicable() {
		return r6Outcome == RuleOutcome.KWALIFIKUJE_SIE || r6Outcome == RuleOutcome.NIE_KWALIFIKUJE_SIE;
	}
}
