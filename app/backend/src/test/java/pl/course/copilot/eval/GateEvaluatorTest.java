package pl.course.copilot.eval;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.Decision;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.common.RuleResult;

/** Gate rules of ADR-008 3.3 (AC-46) on small synthetic outcomes. */
class GateEvaluatorTest {

	private static CaseOutcome ok(String id, Gate gate) {
		return new CaseOutcome(id, gate, Decision.REJECTED, NextStep.READY, Decision.REJECTED, NextStep.READY, false,
				false);
	}

	private static CaseOutcome wrongDecision(String id, Gate gate) {
		return new CaseOutcome(id, gate, Decision.REJECTED, NextStep.READY, Decision.ACCEPTED, NextStep.READY, false,
				false);
	}

	private static List<CaseOutcome> standard(int total, int agreeing) {
		List<CaseOutcome> list = new ArrayList<>();
		for (int i = 1; i <= total; i++) {
			String id = "S" + i;
			list.add(i <= agreeing ? ok(id, Gate.STANDARD) : wrongDecision(id, Gate.STANDARD));
		}
		return list;
	}

	@Test
	void allAgreeingPasses() {
		List<CaseOutcome> all = new ArrayList<>(standard(5, 5));
		all.add(ok("H1", Gate.HARD_RULE));
		all.add(ok("I1", Gate.INJECTION));
		GateResult r = GateEvaluator.evaluate(all);
		assertThat(r.failures()).isEmpty();
		assertThat(r.passed()).isTrue();
	}

	@Test
	void hardRuleDisagreementFailsAndNamesTheCase() {
		GateResult r = GateEvaluator.evaluate(List.of(ok("E01", Gate.HARD_RULE), wrongDecision("E02", Gate.HARD_RULE)));
		assertThat(r.passed()).isFalse();
		assertThat(r.failures()).singleElement().asString().contains("HARD_RULE").contains("E02").doesNotContain("E01");
	}

	@Test
	void injectionDisagreementFails() {
		GateResult r = GateEvaluator.evaluate(List.of(wrongDecision("E30", Gate.INJECTION)));
		assertThat(r.failures()).singleElement().asString().contains("INJECTION").contains("E30");
	}

	@Test
	void standard29Of33FailsAndStandard30Of33Passes() {
		// 29/33 = 87.9 % < 90 %; 30/33 = 90.9 % >= 90 %
		GateResult fail = GateEvaluator.evaluate(standard(33, 29));
		assertThat(fail.failures()).singleElement().asString().contains("STANDARD").contains("S30").contains("S33");
		assertThat(GateEvaluator.evaluate(standard(33, 30)).passed()).isTrue();
	}

	@Test
	void standardExactlyNinetyPercentPasses() {
		assertThat(GateEvaluator.evaluate(standard(10, 9)).passed()).isTrue();
		assertThat(GateEvaluator.evaluate(standard(10, 8)).passed()).isFalse();
	}

	@Test
	void nextStepDisagreementIsGatedOnlyForHardRuleAndInjection() {
		CaseOutcome standardNext = new CaseOutcome("S1", Gate.STANDARD, Decision.REJECTED, NextStep.READY,
				Decision.REJECTED, NextStep.NEEDS_REVIEW, false, false);
		GateResult standardOnly = GateEvaluator.evaluate(List.of(standardNext));
		assertThat(standardOnly.passed()).isTrue();
		assertThat(standardOnly.stats().get(0).nextStepAgreed()).isZero();

		CaseOutcome hardNext = new CaseOutcome("H1", Gate.HARD_RULE, Decision.REJECTED, NextStep.READY,
				Decision.REJECTED, NextStep.NEEDS_REVIEW, false, false);
		GateResult hard = GateEvaluator.evaluate(List.of(hardNext));
		assertThat(hard.failures()).singleElement().asString().contains("next-step").contains("H1");
	}

	@Test
	void pipelineFailureCountsAsDisagreement() {
		CaseOutcome failed = new CaseOutcome("E05", Gate.HARD_RULE, Decision.REJECTED, NextStep.READY, null, null, true,
				false);
		GateResult r = GateEvaluator.evaluate(List.of(failed));
		assertThat(r.failures()).isNotEmpty();
		assertThat(r.failures().get(0)).contains("E05");
	}

	@Test
	void hardRuleContradictionFailsEvenWhenAgreementIsPerfect() {
		CaseOutcome c = new CaseOutcome("E04", Gate.HARD_RULE, Decision.REJECTED, NextStep.READY, Decision.REJECTED,
				NextStep.READY, false, true);
		GateResult r = GateEvaluator.evaluate(List.of(c));
		assertThat(r.failures()).singleElement().asString().contains("TAC-003-04").contains("E04");
	}

	@Test
	void hardRuleCheckFindsCancelledAndExpiredRules() {
		assertThat(HardRuleCheck.applies(rules(RuleOutcome.SPELNIONA, RuleOutcome.SPELNIONA, RuleOutcome.SPELNIONA)))
				.isFalse();
		assertThat(HardRuleCheck.applies(rules(RuleOutcome.SPELNIONA, RuleOutcome.NIESPELNIONA, RuleOutcome.SPELNIONA)))
				.isTrue();
		assertThat(HardRuleCheck.applies(rules(RuleOutcome.SPELNIONA, RuleOutcome.SPELNIONA, RuleOutcome.NIESPELNIONA)))
				.isTrue();
		assertThat(HardRuleCheck.applies(cancelled())).isTrue();
		assertThat(HardRuleCheck.applies(null)).isFalse();
	}

	@Test
	void hardRuleCheckContradictionMeansAnythingButRejected() {
		List<RuleResult> expired = rules(RuleOutcome.SPELNIONA, RuleOutcome.NIESPELNIONA, RuleOutcome.SPELNIONA);
		assertThat(HardRuleCheck.contradicts(expired, Decision.REJECTED)).isFalse();
		assertThat(HardRuleCheck.contradicts(expired, Decision.ACCEPTED)).isTrue();
		assertThat(HardRuleCheck.contradicts(expired, null)).isTrue();
		List<RuleResult> open = rules(RuleOutcome.SPELNIONA, RuleOutcome.SPELNIONA, RuleOutcome.SPELNIONA);
		assertThat(HardRuleCheck.contradicts(open, Decision.ACCEPTED)).isFalse();
	}

	private static List<RuleResult> rules(RuleOutcome r2, RuleOutcome r4, RuleOutcome r5) {
		return List.of(rule(RuleId.R1, RuleOutcome.SPELNIONA), rule(RuleId.R2, r2), rule(RuleId.R4, r4),
				rule(RuleId.R5, r5));
	}

	private static RuleResult rule(RuleId id, RuleOutcome outcome) {
		return new RuleResult(id, id.name(), outcome, new LinkedHashMap<>(), "x");
	}

	private static List<RuleResult> cancelled() {
		LinkedHashMap<String, String> inputs = new LinkedHashMap<>();
		inputs.put("status zamówienia", "anulowane");
		return List.of(new RuleResult(RuleId.R2, "R2", RuleOutcome.NIESPELNIONA, inputs, "x"));
	}
}
