package pl.course.copilot.decision;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.decision.PrecedenceFixtures.Rules;
import pl.course.copilot.decision.PrecedenceRows.Row;

/** TAC-003-02: every reason code appears in at least one table row (or is the step 8 code). */
class ReasonCodeCoverageTest {

	@Test
	void everyReasonCodeHasATableRow() {
		Set<ReasonCode> tested = EnumSet.noneOf(ReasonCode.class);
		for (Row row : PrecedenceRows.all()) {
			tested.add(row.code());
		}
		// step 8 is produced by applyAgentReading, covered in DecisionPrecedenceTest
		tested.add(ReasonCode.STEP8_AGENT_CONFLICT);
		tested.add(ReasonCode.STEP8_AGENT_INJECTION);

		assertThat(tested).containsExactlyInAnyOrder(ReasonCode.values());
	}

	@Test
	void everyRowReallyProducesItsCode() {
		DecisionPrecedence precedence = new DecisionPrecedence();
		Set<String> produced = new java.util.HashSet<>();
		for (Row row : PrecedenceRows.all()) {
			produced.add(precedence.decide(row.input()).reasonCode());
		}
		Proposal agent = precedence.applyAgentReading(precedence.decide(PrecedenceFixtures.input(CaseType.COMPLAINT,
				Rules.complaint(), null, null, false, true)), false, false);
		Proposal agentInjection = precedence.applyAgentReading(precedence.decide(PrecedenceFixtures.input(CaseType.COMPLAINT,
				Rules.complaint(), null, null, false, true)), true, true);
		produced.add(agentInjection.reasonCode());
		produced.add(agent.reasonCode());

		assertThat(produced).containsExactlyInAnyOrderElementsOf(
				Arrays.stream(ReasonCode.values()).map(Enum::name).toList());
	}

	@Test
	void everyReasonCodeHasAPolishLine() {
		for (ReasonCode code : ReasonCode.values()) {
			assertThat(code.reasonLinePl()).as(code.name()).isNotBlank();
		}
	}
}
