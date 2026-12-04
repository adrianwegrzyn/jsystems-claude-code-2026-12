package pl.course.copilot.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class NextStepTest {

	@Test
	void strictnessOrdersReadyBelowAskCustomerBelowNeedsReview() {
		assertThat(NextStep.READY.strictness()).isLessThan(NextStep.ASK_CUSTOMER.strictness());
		assertThat(NextStep.ASK_CUSTOMER.strictness()).isLessThan(NextStep.NEEDS_REVIEW.strictness());
	}

	@Test
	void labelsAndCodes() {
		assertThat(NextStep.READY.labelPl()).isEqualTo("Propozycja gotowa");
		assertThat(NextStep.NEEDS_REVIEW.labelPl()).isEqualTo("Wymaga weryfikacji");
		assertThat(NextStep.ASK_CUSTOMER.labelPl()).isEqualTo("Dopytaj klienta");
		assertThat(NextStep.NEEDS_REVIEW.code()).isEqualTo("NEEDS_REVIEW");
	}

	@Test
	void proposalAgentConflictCopy() {
		Proposal p = new Proposal(Decision.ACCEPTED, NextStep.READY, "STEP7", "x", false, List.of(JudgmentId.J3),
				List.of(), false, false, false);
		Proposal q = p.withAgentConflict();
		assertThat(p.agentConflict()).isFalse();
		assertThat(q.agentConflict()).isTrue();
		assertThat(q.decision()).isEqualTo(Decision.ACCEPTED);
	}

	@Test
	void stageOrderAndLabels() {
		assertThat(Stage.values()).containsExactly(Stage.IMAGE, Stage.RULES, Stage.JEV, Stage.AGENT);
		assertThat(RuleId.R4.labelPl()).isEqualTo("Okno zwrotu (14 dni)");
	}
}
