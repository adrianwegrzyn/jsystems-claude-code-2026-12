package pl.course.copilot.decision;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.decision.PrecedenceFixtures.Rules;

/** ADR-003 section 8 "Missing Jev" and "History ignored". */
class MissingJevTest {

	private final DecisionPrecedence precedence = new DecisionPrecedence();

	@Test
	void hardRuleCasesAreUnchangedWithoutJudgments() {
		for (CaseType type : CaseType.values()) {
			Rules rules = type == CaseType.RETURN ? Rules.ret().r4(RuleOutcome.NIESPELNIONA)
					: Rules.complaint().r5(RuleOutcome.NIESPELNIONA);
			var p = precedence.decide(PrecedenceFixtures.input(type, rules, null, null, false, true));

			assertThat(p.decision()).isEqualTo(Decision.REJECTED);
			assertThat(p.decidedByHardRule()).isTrue();
			assertThat(p.nextStep()).isEqualTo(NextStep.NEEDS_REVIEW);
		}
	}

	@Test
	void otherwiseNoDecisionAndReview() {
		for (List<pl.course.copilot.common.Judgment> js : java.util.Arrays.asList(null, List.<pl.course.copilot.common.Judgment>of())) {
			var p = precedence.decide(PrecedenceFixtures.input(CaseType.COMPLAINT, Rules.complaint(), js, null, false, true));

			assertThat(p.decision()).isNull();
			assertThat(p.nextStep()).isEqualTo(NextStep.NEEDS_REVIEW);
			assertThat(p.decidedByHardRule()).isFalse();
			assertThat(p.judgmentsUsed()).isEmpty();
		}
	}

	@Test
	void sellerFaultStillDecidesWithoutJudgments() {
		var p = precedence.decide(PrecedenceFixtures.input(CaseType.COMPLAINT,
				Rules.complaint().r7(RuleOutcome.SPELNIONA), null, null, false, true));

		assertThat(p.decision()).isEqualTo(Decision.ACCEPTED);
		assertThat(p.nextStep()).isEqualTo(NextStep.NEEDS_REVIEW);
	}

	@Test
	void historyIsNotAParameter() {
		// "History ignored": the input type has no history component at all, so two cases that differ only in
		// earlier complaints are the same PrecedenceInput and must give identical proposals.
		assertThat(java.util.Arrays.stream(PrecedenceInput.class.getRecordComponents())
				.map(c -> c.getName().toLowerCase())).noneMatch(n -> n.contains("histor") || n.contains("customer"));

		var in = PrecedenceFixtures.input(CaseType.COMPLAINT, Rules.complaint(),
				PrecedenceFixtures.judgments("NIE", "TAK", "ACCEPTED", "READY"), null, false, false);
		var again = PrecedenceFixtures.input(CaseType.COMPLAINT, Rules.complaint(),
				PrecedenceFixtures.judgments("NIE", "TAK", "ACCEPTED", "READY"), null, false, false);

		assertThat(precedence.decide(in)).isEqualTo(precedence.decide(again));
	}
}
