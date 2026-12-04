package pl.course.copilot.llm.agent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import pl.course.copilot.common.Decision;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.JudgmentId;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.common.RuleResult;
import pl.course.copilot.decision.DecisionPrecedence;
import pl.course.copilot.llm.guard.AssemblyInput;
import pl.course.copilot.llm.guard.Conflict;
import pl.course.copilot.llm.guard.MessageAssembler;

/**
 * The pure part of the AGENT stage: validation of a model output and steps 4-6 of ADR-002 section 3.4 (apply the
 * agent's reading, build the conflict section, assemble the message). No I/O.
 */
public class AgentPostProcess {

	static final String R6_QUOTE_KEY = "treść wpisu";

	/** Result of steps 4-6. */
	public record Finished(String messageMarkdown, Proposal finalProposal, boolean injectionDetected) {
	}

	private final MessageAssembler assembler;
	private final DecisionPrecedence precedence;

	public AgentPostProcess(MessageAssembler assembler, DecisionPrecedence precedence) {
		this.assembler = assembler;
		this.precedence = precedence;
	}

	/** The problems of an output, empty when it is valid. */
	public List<String> validate(AgentCaseInput in, AgentOutput out) {
		List<String> problems = new ArrayList<>();
		if (out == null) {
			problems.add("brak odpowiedzi");
			return problems;
		}
		if (blank(out.justificationPl())) {
			problems.add("justificationPl jest puste");
		}
		boolean ask = in.proposal().nextStep() == NextStep.ASK_CUSTOMER;
		if (ask && (out.customerQuestionsPl() == null || out.customerQuestionsPl().stream().allMatch(AgentPostProcess::blank))) {
			problems.add("customerQuestionsPl jest puste, a następny krok to Dopytaj klienta");
		}
		if (!out.ownReadingAgrees() && blank(out.disagreementPl())) {
			problems.add("disagreementPl jest puste, a ownReadingAgrees to false");
		}
		return problems;
	}

	public Finished finish(AgentCaseInput in, AgentOutput out) {
		Proposal code = in.proposal();
		Proposal fin = precedence.applyAgentReading(code, out.ownReadingAgrees(), out.injectionSuspected());
		boolean injection = code.injectionDetected() || out.injectionSuspected();

		Conflict conflict = conflictOf(code, in.judgments(), out.ownReadingAgrees(), out.disagreementPl());

		List<String> questions = out.customerQuestionsPl() == null ? List.of()
				: out.customerQuestionsPl().stream().filter(q -> !blank(q)).map(String::strip).toList();
		String message = assembler.assemble(new AssemblyInput(fin.decision(), fin.nextStep(),
				BasisRules.forProposal(code, in.rules()), out.justificationPl().strip(), r6Quote(in.rules()), conflict,
				injection, out.nextStepInstructionsPl(), questions));
		return new Finished(message, fin, injection);
	}

	/**
	 * The two sides of the "Konflikt" section, or null without a conflict: the agent's disagreement and/or the J3
	 * judgment against the code proposal (decision label and reason line). Also used by the case view, so the panel and
	 * the first message word a conflict the same way.
	 */
	public static Conflict conflictOf(Proposal code, List<Judgment> judgments, boolean agentAgrees,
			String disagreementPl) {
		String codeSide = (code.decision() == null ? "brak propozycji" : code.decision().labelPl()) + " — "
				+ code.reasonLinePl();
		String j3Side = code.j3Conflict() ? j3Text(judgments) : null;
		String agentSide = agentAgrees ? null
				: (blank(disagreementPl) ? "Asystent nie potwierdza propozycji." : disagreementPl.strip());
		if (agentSide != null && j3Side != null) {
			return new Conflict(agentSide + "; ocena modelu decyzyjnego: " + j3Side, codeSide);
		}
		if (agentSide != null) {
			return new Conflict(agentSide, codeSide);
		}
		if (j3Side != null) {
			return new Conflict(j3Side, codeSide);
		}
		return null;
	}

	private static String r6Quote(List<RuleResult> rules) {
		for (RuleResult r : rules) {
			if (r.id() == RuleId.R6
					&& (r.result() == RuleOutcome.KWALIFIKUJE_SIE || r.result() == RuleOutcome.NIE_KWALIFIKUJE_SIE)) {
				return r.inputs().get(R6_QUOTE_KEY);
			}
		}
		return null;
	}

	private static String j3Text(List<Judgment> judgments) {
		if (judgments == null) {
			return null;
		}
		for (Judgment j : judgments) {
			if (j.id() == JudgmentId.J3) {
				String value = j.value();
				for (Decision d : Decision.values()) {
					if (value != null && d.name().equals(value.trim().toUpperCase(Locale.ROOT))) {
						value = d.labelPl();
					}
				}
				return j.labelPl() + " (J3): " + value + ", pewność " + Math.round(j.probability() * 100) + "%";
			}
		}
		return null;
	}

	private static boolean blank(String s) {
		return s == null || s.isBlank();
	}
}
