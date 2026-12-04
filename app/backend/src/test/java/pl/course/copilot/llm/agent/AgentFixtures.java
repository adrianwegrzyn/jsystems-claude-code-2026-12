package pl.course.copilot.llm.agent;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.ImageDescription.Cause;
import pl.course.copilot.common.ImageDescription.ImageQuality;
import pl.course.copilot.common.ImageDescription.PlausibleCause;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.JudgmentId;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.OrderVerification;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.common.RuleResult;
import pl.course.copilot.decision.ReasonCode;
import pl.course.copilot.sampledata.HistoryEntry;

/** Synthetic inputs for the pure agent-stage tests. No model output is simulated here. */
final class AgentFixtures {

	static final LocalDate BUSINESS = LocalDate.parse("2026-07-01");
	static final String QUOTE = "Znany problem: przyspieszona degradacja ogniwa baterii.";

	private AgentFixtures() {
	}

	static RuleResult rule(RuleId id, RuleOutcome outcome, String... kv) {
		LinkedHashMap<String, String> inputs = new LinkedHashMap<>();
		for (int i = 0; i < kv.length; i += 2) {
			inputs.put(kv[i], kv[i + 1]);
		}
		return new RuleResult(id, id.labelPl(), outcome, inputs, "Wyjaśnienie " + id + ".");
	}

	/** A complaint rule set: warranty met, R6 as given, with a quote. */
	static List<RuleResult> complaintRules(RuleOutcome r6) {
		return List.of(
				rule(RuleId.R1, RuleOutcome.SPELNIONA, "numer zamówienia", "1001"),
				rule(RuleId.R2, RuleOutcome.SPELNIONA, "status zamówienia", "zrealizowane"),
				rule(RuleId.R3, RuleOutcome.SPELNIONA, "data zakupu", "2026-06-25", "źródło daty zakupu", "zamówienie",
						"data biznesowa", "2026-07-01", "dni od zakupu", "6"),
				rule(RuleId.R4, RuleOutcome.NIE_DOTYCZY, "typ sprawy", "reklamacja"),
				rule(RuleId.R5, RuleOutcome.SPELNIONA, "data zakupu", "2026-06-25", "koniec gwarancji", "2028-06-25",
						"data biznesowa", "2026-07-01"),
				rule(RuleId.R6, r6, "produkt", "Nexon X15", "plik karty", "nexon-x15.md", "treść wpisu", QUOTE),
				rule(RuleId.R7, RuleOutcome.NIE_DOTYCZY, "kategoria przyczyny", "Problem z baterią"));
	}

	/** A return on day 15: R4 failed. */
	static List<RuleResult> returnDay15Rules() {
		return List.of(
				rule(RuleId.R1, RuleOutcome.SPELNIONA, "numer zamówienia", "1002"),
				rule(RuleId.R2, RuleOutcome.SPELNIONA, "status zamówienia", "zrealizowane"),
				rule(RuleId.R3, RuleOutcome.SPELNIONA, "data zakupu", "2026-06-16", "źródło daty zakupu", "zamówienie",
						"data biznesowa", "2026-07-01", "dni od zakupu", "15"),
				rule(RuleId.R4, RuleOutcome.NIESPELNIONA, "dni od zakupu", "15", "limit", "14"),
				rule(RuleId.R5, RuleOutcome.NIE_DOTYCZY, "typ sprawy", "zwrot", "kategoria przyczyny", "Zmiana decyzji"),
				rule(RuleId.R6, RuleOutcome.NIE_DOTYCZY, "typ sprawy", "zwrot"),
				rule(RuleId.R7, RuleOutcome.NIE_DOTYCZY, "kategoria przyczyny", "Zmiana decyzji"));
	}

	static Proposal proposal(Decision decision, NextStep next, ReasonCode code, boolean hardRule) {
		return new Proposal(decision, next, code.name(), code.reasonLinePl(), hardRule, List.of(), List.of(), false,
				false, false);
	}

	static Proposal withFlags(Proposal p, boolean j3Conflict, boolean injection) {
		return new Proposal(p.decision(), p.nextStep(), p.reasonCode(), p.reasonLinePl(), p.decidedByHardRule(),
				p.judgmentsUsed(), p.lowConfidence(), j3Conflict, p.agentConflict(), injection);
	}

	static ImageDescription complaintImage() {
		return new ImageDescription("urządzenie", ImageQuality.OK, false, "Opis zdjęcia testowego.", null, null, null,
				null, null, List.of(new PlausibleCause(Cause.UNKNOWN, "Nie da się ocenić.")));
	}

	static List<Judgment> judgments() {
		return List.of(
				new Judgment(JudgmentId.J1, JudgmentId.J1.labelPl(), "TAK", 0.93, 0.80, false, true),
				new Judgment(JudgmentId.J2, JudgmentId.J2.labelPl(), "NIE", 0.71, 0.80, true, true),
				new Judgment(JudgmentId.J3, JudgmentId.J3.labelPl(), "ACCEPTED", 0.88, 0.80, false, true),
				new Judgment(JudgmentId.J4, JudgmentId.J4.labelPl(), "READY", 0.90, 0.80, false, true));
	}

	static AgentCaseInput input(CaseType type, List<RuleResult> rules, Proposal proposal, String description) {
		return new AgentCaseInput("case-1", type,
				type == CaseType.RETURN ? ReasonCategory.CHANGED_MIND : ReasonCategory.BATTERY_ISSUE,
				"1001", "Nexon X15", description, OrderVerification.VERIFIED, null, complaintImage(), rules,
				judgments(), proposal,
				List.of(new HistoryEntry("2025-03-14", "Pixelon P9 Lite", "COMPLAINT", "ACCEPTED", "HISTORICAL")),
				BUSINESS);
	}

	static AgentOutput agrees() {
		return new AgentOutput("Reguła R1 Zamówienie istnieje jest spełniona.", "Przekaż sprawę dalej.", List.of(),
				true, "", false);
	}
}
