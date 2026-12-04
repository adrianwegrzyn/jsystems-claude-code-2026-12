package pl.course.copilot.decision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.JudgmentId;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.decision.PrecedenceFixtures.Rules;
import pl.course.copilot.decision.PrecedenceRows.Row;

/** ADR-003 3.5 precedence table (with review decisions A1-A9), plus step 8 (agent reading). */
class DecisionPrecedenceTest {

	private final DecisionPrecedence precedence = new DecisionPrecedence();

	static Stream<Row> rows() {
		return PrecedenceRows.all().stream();
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("rows")
	void tableRow(Row row) {
		Proposal p = precedence.decide(row.input());

		assertThat(p.decision()).as("decision").isEqualTo(row.decision());
		assertThat(p.nextStep()).as("next step").isEqualTo(row.next());
		assertThat(p.reasonCode()).as("reason code").isEqualTo(row.code().name());
		assertThat(p.decidedByHardRule()).as("hard rule").isEqualTo(row.hard());
		assertThat(p.j3Conflict()).as("j3 conflict").isEqualTo(row.conflict());
		assertThat(p.lowConfidence()).as("low confidence").containsExactlyElementsOf(row.low());
		if (row.used() != null) {
			assertThat(p.judgmentsUsed()).as("judgments used").containsExactlyElementsOf(row.used());
		}
		assertThat(p.reasonLinePl()).as("reason line").isNotBlank().startsWith(row.code().reasonLinePl());
		assertThat(p.agentConflict()).isFalse();
	}

	@Test
	void everyRowIsReachableFromTheTableAlone() {
		// guards against an accidentally shrunk table: one row per step, trigger and review decision
		assertThat(PrecedenceRows.all()).hasSizeGreaterThanOrEqualTo(60);
	}

	@Test
	void noProposalLineIsTheConsultantSentence() {
		Proposal p = precedence.decide(PrecedenceFixtures.input(CaseType.COMPLAINT, Rules.complaint(), null, null, false, true));

		assertThat(p.decision()).isNull();
		assertThat(p.reasonLinePl()).isEqualTo("Brak propozycji — decyzję podejmuje konsultant");
	}

	// ---- A9: J1 counts only when R6 is kwalifikuje się / nie kwalifikuje się, derived from R6 ----

	@Test
	void j1IsIgnoredWhenR6IsNeitherQualifyingNorNotQualifying() {
		for (RuleOutcome r6 : List.of(RuleOutcome.BRAK_KARTY_PRODUKTU, RuleOutcome.BRAK_ZNANEGO_PROBLEMU,
				RuleOutcome.BRAK_DANYCH, RuleOutcome.NIE_DOTYCZY)) {
			var withTak = precedence.decide(PrecedenceFixtures.input(CaseType.COMPLAINT, Rules.complaint().r6(r6),
					PrecedenceFixtures.judgments("TAK", 0.1, "NIE", 0.9, "ACCEPTED", 0.9, "READY", 0.9), null, false, false));
			var withNie = precedence.decide(PrecedenceFixtures.input(CaseType.COMPLAINT, Rules.complaint().r6(r6),
					PrecedenceFixtures.judgments("NIE", 0.9, "NIE", 0.9, "ACCEPTED", 0.9, "READY", 0.9), null, false, false));

			assertThat(withTak).as(r6.name()).isEqualTo(withNie);
			assertThat(withTak.lowConfidence()).as(r6.name()).doesNotContain(JudgmentId.J1);
		}
	}

	@Test
	void j1CountsFromR6EvenWhenTheJudgmentIsMarkedNotApplicable() {
		var js = new ArrayList<>(PrecedenceFixtures.judgments("TAK", "NIE", "ACCEPTED", "READY"));
		js.set(0, PrecedenceFixtures.j(JudgmentId.J1, "TAK", 0.9, false));

		Proposal p = precedence.decide(PrecedenceFixtures.input(CaseType.COMPLAINT, Rules.complaint().r6(RuleOutcome.KWALIFIKUJE_SIE),
				js, null, false, false));

		assertThat(p.reasonCode()).isEqualTo(ReasonCode.STEP5A_KNOWN_ISSUE.name());
	}

	@Test
	void j1AbsentForAQualifyingR6FallsThroughToStep7() {
		var js = PrecedenceFixtures.judgments("TAK", "NIE", "ACCEPTED", "READY").stream()
				.filter(j -> j.id() != JudgmentId.J1).toList();

		Proposal p = precedence.decide(PrecedenceFixtures.input(CaseType.COMPLAINT, Rules.complaint().r6(RuleOutcome.KWALIFIKUJE_SIE),
				js, null, false, false));

		assertThat(p.reasonCode()).isEqualTo(ReasonCode.STEP7_JEV.name());
	}

	// ---- step 8 ----

	private Proposal ready5b() {
		Proposal base = precedence.decide(PrecedenceFixtures.input(CaseType.COMPLAINT, Rules.complaint(),
				PrecedenceFixtures.judgments("NIE", "TAK", "REJECTED", "READY"), null, false, false));
		assertThat(base.nextStep()).isEqualTo(NextStep.READY);
		return base;
	}

	@Test
	void step8AgentDisagreementKeepsDecisionAndRaisesNextStep() {
		Proposal p = precedence.applyAgentReading(ready5b(), false, false);

		assertThat(p.decision()).isEqualTo(Decision.REJECTED);
		assertThat(p.nextStep()).isEqualTo(NextStep.NEEDS_REVIEW);
		assertThat(p.agentConflict()).isTrue();
		assertThat(p.injectionDetected()).isFalse();
		assertThat(p.reasonCode()).isEqualTo(ReasonCode.STEP8_AGENT_CONFLICT.name());
		assertThat(p.reasonLinePl()).startsWith(ReasonCode.STEP8_AGENT_CONFLICT.reasonLinePl());
	}

	@Test
	void step8AgreementWithoutInjectionChangesNothing() {
		Proposal base = ready5b();

		assertThat(precedence.applyAgentReading(base, true, false)).isEqualTo(base);
	}

	@Test
	void step8AgentReportedInjectionRaisesNextStepAndKeepsDecision() {
		Proposal p = precedence.applyAgentReading(ready5b(), true, true);

		assertThat(p.decision()).isEqualTo(Decision.REJECTED);
		assertThat(p.nextStep()).isEqualTo(NextStep.NEEDS_REVIEW);
		assertThat(p.injectionDetected()).isTrue();
		assertThat(p.agentConflict()).isFalse();
		assertThat(p.reasonCode()).isEqualTo(ReasonCode.STEP8_AGENT_INJECTION.name());
		assertThat(p.reasonLinePl()).startsWith(ReasonCode.STEP8_AGENT_INJECTION.reasonLinePl());
	}

	@Test
	void step8DisagreementAndInjectionTogether() {
		Proposal p = precedence.applyAgentReading(ready5b(), false, true);

		assertThat(p.nextStep()).isEqualTo(NextStep.NEEDS_REVIEW);
		assertThat(p.agentConflict()).isTrue();
		assertThat(p.injectionDetected()).isTrue();
		assertThat(p.reasonCode()).isEqualTo(ReasonCode.STEP8_AGENT_CONFLICT.name());
		assertThat(p.decision()).isEqualTo(Decision.REJECTED);
	}

	@Test
	void step8OnHardRuleKeepsDecisionAndHardFlag() {
		Proposal base = precedence.decide(PrecedenceFixtures.input(CaseType.RETURN, Rules.ret().r4(RuleOutcome.NIESPELNIONA),
				PrecedenceFixtures.judgments("NIE", "NIE", "ACCEPTED", "READY"), null, false, false));
		assertThat(base.nextStep()).isEqualTo(NextStep.READY);

		for (boolean[] reading : new boolean[][] {{false, false}, {true, true}, {false, true}}) {
			Proposal p = precedence.applyAgentReading(base, reading[0], reading[1]);

			assertThat(p.decision()).isEqualTo(Decision.REJECTED);
			assertThat(p.decidedByHardRule()).isTrue();
			assertThat(p.nextStep()).isEqualTo(NextStep.NEEDS_REVIEW);
		}
	}

	@Test
	void step8IsIdempotent() {
		for (boolean[] reading : new boolean[][] {{false, false}, {true, true}, {false, true}}) {
			Proposal once = precedence.applyAgentReading(ready5b(), reading[0], reading[1]);

			assertThat(precedence.applyAgentReading(once, reading[0], reading[1])).isEqualTo(once);
		}
	}

	@Test
	void withAgentConflictCannotDisableStep8() {
		// Proposal.withAgentConflict() sets the flag without raising the next step: step 8 must still raise it.
		Proposal flagged = ready5b().withAgentConflict();
		assertThat(flagged.nextStep()).isEqualTo(NextStep.READY);

		Proposal p = precedence.applyAgentReading(flagged, false, false);

		assertThat(p.nextStep()).isEqualTo(NextStep.NEEDS_REVIEW);
		assertThat(p.agentConflict()).isTrue();
	}

	// ---- totality / validation ----

	@Test
	void nullRulesListIsRejectedWithAClearMessage() {
		assertThatThrownBy(() -> new PrecedenceInput(CaseType.COMPLAINT, null, null, null, null, false, false))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("rules");
	}

	@Test
	void nullCaseTypeIsRejected() {
		assertThatThrownBy(() -> new PrecedenceInput(null, null, List.of(), null, null, false, false))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("caseType");
	}

	@Test
	void sparseInputsNeverThrow() {
		for (CaseType type : CaseType.values()) {
			// no rules at all: every rule reads as "brak danych"
			var empty = new PrecedenceInput(type, null, List.of(), null, null, false, false);
			assertThat(precedence.decide(empty).decision()).isNull();
			assertThat(precedence.decide(empty).nextStep()).isEqualTo(NextStep.NEEDS_REVIEW);
			// judgments with null values, unparseable decisions, no J3/J4
			var odd = new ArrayList<>(PrecedenceFixtures.judgments(null, null, "MAYBE", null));
			var in = new PrecedenceInput(type, null, Rules.complaint().build(), odd, null, true, true);
			assertThat(precedence.decide(in).nextStep()).isEqualTo(NextStep.NEEDS_REVIEW);
			var onlyJ2 = List.of(PrecedenceFixtures.j(JudgmentId.J2, "TAK", 0.9));
			assertThat(precedence.decide(new PrecedenceInput(type, null, Rules.ret().build(), onlyJ2, null, false, false))
					.decision()).isNull();
		}
	}

	@Test
	void nanProbabilityCountsAsLowConfidence() {
		assertThat(PrecedenceFixtures.T80.isLow(Double.NaN, JudgmentId.J2)).isTrue();
	}
}
