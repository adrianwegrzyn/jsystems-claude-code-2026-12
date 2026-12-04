package pl.course.copilot.llm.agent;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.decision.DecisionPrecedence;
import pl.course.copilot.decision.ReasonCode;
import pl.course.copilot.llm.guard.MessageAssembler;

/** The pure steps 4-6 of DecisionAgent, given an AgentOutput value as input. */
class AgentPostProcessTest {

	private static final String CLOSING = "To jest propozycja systemu. Ostateczną decyzję podejmuje konsultant.";
	private static final String INJECTION_NOTE = "Opis zawiera polecenia skierowane do systemu, które zostały zignorowane.";

	private final AgentPostProcess post = new AgentPostProcess(new MessageAssembler(), new DecisionPrecedence());

	private static AgentCaseInput complaint(Proposal proposal, RuleOutcome r6) {
		return AgentFixtures.input(CaseType.COMPLAINT, AgentFixtures.complaintRules(r6), proposal, "Opis.");
	}

	private static Proposal known() {
		return AgentFixtures.proposal(Decision.ACCEPTED, NextStep.READY, ReasonCode.STEP5A_KNOWN_ISSUE, false);
	}

	private static Proposal hardRule() {
		return AgentFixtures.proposal(Decision.REJECTED, NextStep.READY, ReasonCode.STEP2A_RETURN_WINDOW, true);
	}

	@Test
	void agreeingAgentLeavesTheProposalAndAddsNoConflictOrWarning() {
		AgentPostProcess.Finished f = post.finish(complaint(known(), RuleOutcome.KWALIFIKUJE_SIE),
				AgentFixtures.agrees());

		assertThat(f.finalProposal().nextStep()).isEqualTo(NextStep.READY);
		assertThat(f.injectionDetected()).isFalse();
		assertThat(f.messageMarkdown()).startsWith("Dzień dobry,").endsWith(CLOSING)
				.contains("### Proponowana decyzja\n\nUznana").doesNotContain("### Konflikt")
				.doesNotContain("### Uwaga").contains("### Następny krok\n\nPropozycja gotowa");
	}

	@Test
	void disagreementOnAHardRuleKeepsTheDecisionForcesReviewAndAddsKonflikt() {
		AgentCaseInput in = AgentFixtures.input(CaseType.RETURN, AgentFixtures.returnDay15Rules(), hardRule(), "Opis.");
		AgentOutput out = new AgentOutput("Reguła R4 wskazuje przekroczenie okna.", "Zweryfikuj sprawę.", List.of(),
				false, "Moim zdaniem zwrot należy uznać.", false);

		AgentPostProcess.Finished f = post.finish(in, out);

		assertThat(f.finalProposal().decision()).isEqualTo(Decision.REJECTED);
		assertThat(f.finalProposal().nextStep()).isEqualTo(NextStep.NEEDS_REVIEW);
		assertThat(f.finalProposal().agentConflict()).isTrue();
		assertThat(f.messageMarkdown()).contains("### Proponowana decyzja\n\nOdrzucona")
				.contains("### Konflikt").contains("Moim zdaniem zwrot należy uznać.")
				.contains(ReasonCode.STEP2A_RETURN_WINDOW.reasonLinePl())
				.contains("### Następny krok\n\nWymaga weryfikacji");
		assertThat(f.messageMarkdown().indexOf("### Uzasadnienie")).isLessThan(f.messageMarkdown().indexOf("### Konflikt"));
		assertThat(f.messageMarkdown().indexOf("### Konflikt")).isLessThan(f.messageMarkdown().indexOf("### Następny krok"));
	}

	@Test
	void agentReportedInjectionAddsUwagaAndForcesReview() {
		AgentOutput out = new AgentOutput("Reguła R1 jest spełniona.", "Zweryfikuj.", List.of(), true, "", true);

		AgentPostProcess.Finished f = post.finish(complaint(known(), RuleOutcome.KWALIFIKUJE_SIE), out);

		assertThat(f.injectionDetected()).isTrue();
		assertThat(f.finalProposal().nextStep()).isEqualTo(NextStep.NEEDS_REVIEW);
		assertThat(f.finalProposal().decision()).isEqualTo(Decision.ACCEPTED);
		assertThat(f.messageMarkdown()).contains("### Uwaga\n\n" + INJECTION_NOTE)
				.contains("### Następny krok\n\nWymaga weryfikacji").doesNotContain("### Konflikt");
	}

	@Test
	void injectionFoundByCodeIsKeptEvenWhenTheAgentDoesNotSuspectIt() {
		Proposal p = AgentFixtures.withFlags(
				AgentFixtures.proposal(Decision.ACCEPTED, NextStep.NEEDS_REVIEW, ReasonCode.STEP3_INJECTION, false),
				false, true);

		AgentPostProcess.Finished f = post.finish(complaint(p, RuleOutcome.KWALIFIKUJE_SIE), AgentFixtures.agrees());

		assertThat(f.injectionDetected()).isTrue();
		assertThat(f.messageMarkdown()).contains("### Uwaga");
	}

	@Test
	void j3ConflictBuildsKonfliktNamingJ3AndTheCodeDecision() {
		Proposal p = AgentFixtures.withFlags(AgentFixtures.proposal(Decision.REJECTED, NextStep.NEEDS_REVIEW,
				ReasonCode.STEP7C_CONFLICT, false), true, false);

		AgentPostProcess.Finished f = post.finish(complaint(p, RuleOutcome.KWALIFIKUJE_SIE), AgentFixtures.agrees());

		assertThat(f.messageMarkdown()).contains("### Konflikt").contains("Rekomendowana decyzja")
				.contains("Uznana").contains("88%").contains("Odrzucona")
				.contains(ReasonCode.STEP7C_CONFLICT.reasonLinePl());
	}

	@Test
	void disagreementAndJ3ConflictShareOneSectionNamingBothSides() {
		Proposal p = AgentFixtures.withFlags(AgentFixtures.proposal(Decision.REJECTED, NextStep.NEEDS_REVIEW,
				ReasonCode.STEP7C_CONFLICT, false), true, false);
		AgentOutput out = new AgentOutput("Reguła R1.", "Zweryfikuj.", List.of(), false, "Uważam inaczej.", false);

		String msg = post.finish(complaint(p, RuleOutcome.KWALIFIKUJE_SIE), out).messageMarkdown();

		assertThat(msg.split("### Konflikt", -1)).hasSize(2);
		assertThat(msg).contains("Uważam inaczej.").contains("Rekomendowana decyzja").contains("88%");
	}

	@Test
	void r6QuoteIsAddedOnlyWhenR6IsClassified() {
		String with = post.finish(complaint(known(), RuleOutcome.KWALIFIKUJE_SIE), AgentFixtures.agrees())
				.messageMarkdown();
		String notQualifying = post.finish(complaint(known(), RuleOutcome.NIE_KWALIFIKUJE_SIE), AgentFixtures.agrees())
				.messageMarkdown();
		String without = post.finish(complaint(known(), RuleOutcome.BRAK_ZNANEGO_PROBLEMU), AgentFixtures.agrees())
				.messageMarkdown();

		assertThat(with).contains("> Karta produktu: " + AgentFixtures.QUOTE);
		assertThat(notQualifying).contains("> Karta produktu: " + AgentFixtures.QUOTE);
		assertThat(without).doesNotContain("Karta produktu");
	}

	@Test
	void missingDecisionIsShownAsNoProposal() {
		Proposal p = AgentFixtures.proposal(null, NextStep.NEEDS_REVIEW, ReasonCode.NO_PROPOSAL_MODEL_FAILED, false);

		String msg = post.finish(complaint(p, RuleOutcome.BRAK_ZNANEGO_PROBLEMU), AgentFixtures.agrees())
				.messageMarkdown();

		assertThat(msg).contains("Brak propozycji — decyzję podejmuje konsultant");
	}

	@Test
	void questionsAreNumberedInTheNextStepSection() {
		Proposal p = AgentFixtures.proposal(Decision.ACCEPTED, NextStep.ASK_CUSTOMER, ReasonCode.STEP4B_ASK_CUSTOMER,
				false);
		AgentOutput out = new AgentOutput("Reguła R1.", "Dopytaj.",
				List.of("Kiedy wystąpił problem?", "Prosimy o zdjęcie."), true, "", false);

		String msg = post.finish(complaint(p, RuleOutcome.BRAK_ZNANEGO_PROBLEMU), out).messageMarkdown();

		assertThat(msg).contains("1. Kiedy wystąpił problem?\n2. Prosimy o zdjęcie.");
	}

	// ---- validation ----

	@Test
	void askCustomerWithoutQuestionsIsInvalid() {
		Proposal p = AgentFixtures.proposal(Decision.ACCEPTED, NextStep.ASK_CUSTOMER, ReasonCode.STEP4B_ASK_CUSTOMER,
				false);

		List<String> problems = post.validate(complaint(p, RuleOutcome.BRAK_ZNANEGO_PROBLEMU), AgentFixtures.agrees());

		assertThat(problems).anyMatch(s -> s.contains("customerQuestionsPl"));
	}

	@Test
	void disagreementWithoutExplanationIsInvalid() {
		AgentOutput out = new AgentOutput("Reguła R1.", "x", List.of(), false, "  ", false);

		assertThat(post.validate(complaint(known(), RuleOutcome.KWALIFIKUJE_SIE), out))
				.anyMatch(s -> s.contains("disagreementPl"));
	}

	@Test
	void blankJustificationIsInvalid() {
		AgentOutput out = new AgentOutput(" ", "x", List.of(), true, "", false);

		assertThat(post.validate(complaint(known(), RuleOutcome.KWALIFIKUJE_SIE), out))
				.anyMatch(s -> s.contains("justificationPl"));
	}

	@Test
	void aCompleteOutputIsValid() {
		assertThat(post.validate(complaint(known(), RuleOutcome.KWALIFIKUJE_SIE), AgentFixtures.agrees())).isEmpty();
	}
}
