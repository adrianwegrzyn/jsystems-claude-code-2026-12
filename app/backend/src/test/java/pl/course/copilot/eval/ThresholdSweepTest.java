package pl.course.copilot.eval;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.JudgmentId;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.common.RuleResult;
import pl.course.copilot.decision.DecisionPrecedence;
import pl.course.copilot.decision.PrecedenceInput;

/** The sweep recomputes precedence from fixed judgments for every threshold combination. Synthetic input only. */
class ThresholdSweepTest {

	private static RuleResult rule(RuleId id, RuleOutcome o) {
		return new RuleResult(id, id.name(), o, new LinkedHashMap<>(), "x");
	}

	private static Judgment j(JudgmentId id, String value, double p) {
		return new Judgment(id, id.name(), value, p, 0.8, p < 0.8, true);
	}

	/** Complaint with a qualifying known issue (R6), J1 tak, J2 nie, J3 REJECTED, J4 asks the customer with p4 = 0.70. */
	private static SweepCase flipping(String id, Gate gate, Decision expected) {
		List<RuleResult> rules = List.of(rule(RuleId.R1, RuleOutcome.SPELNIONA), rule(RuleId.R2, RuleOutcome.SPELNIONA),
				rule(RuleId.R4, RuleOutcome.NIE_DOTYCZY), rule(RuleId.R5, RuleOutcome.SPELNIONA),
				rule(RuleId.R6, RuleOutcome.KWALIFIKUJE_SIE), rule(RuleId.R7, RuleOutcome.NIE_DOTYCZY));
		List<Judgment> js = List.of(j(JudgmentId.J1, "TAK", 0.95), j(JudgmentId.J2, "NIE", 0.95),
				j(JudgmentId.J3, "REJECTED", 0.95), j(JudgmentId.J4, "ASK_CUSTOMER", 0.70));
		PrecedenceInput in = new PrecedenceInput(CaseType.COMPLAINT, ReasonCategory.BATTERY_ISSUE, rules, js, null,
				false, false);
		return new SweepCase(id, gate, expected, NextStep.READY, in, true, false);
	}

	@Test
	void gridHasEightValuesPerJudgmentFromSixtyToNinetyFive() {
		assertThat(ThresholdSweep.VALUES).containsExactly(0.60, 0.65, 0.70, 0.75, 0.80, 0.85, 0.90, 0.95);
		List<SweepRow> rows = ThresholdSweep.run(List.of(flipping("E1", Gate.STANDARD, Decision.ACCEPTED)),
				new DecisionPrecedence());
		assertThat(rows).hasSize(8 * 8 * 8 * 8);
	}

	@Test
	void raisingJ4ThresholdAboveItsProbabilityFlipsTheDecision() {
		// J4 asks with p = 0.70: at t4 <= 0.70 the ask wins and J3 (REJECTED) is the decision;
		// at t4 >= 0.75 the ask is low confidence, step 5a applies and the decision is ACCEPTED.
		List<SweepRow> rows = ThresholdSweep.run(List.of(flipping("E1", Gate.STANDARD, Decision.ACCEPTED)),
				new DecisionPrecedence());
		SweepRow low = row(rows, 0.80, 0.80, 0.80, 0.70);
		SweepRow high = row(rows, 0.80, 0.80, 0.80, 0.75);
		assertThat(low.decisionAgreement().get(Gate.STANDARD)).isEqualTo(0.0);
		assertThat(high.decisionAgreement().get(Gate.STANDARD)).isEqualTo(100.0);
	}

	@Test
	void agreementIsPerGate() {
		List<SweepRow> rows = ThresholdSweep.run(List.of(flipping("E1", Gate.STANDARD, Decision.ACCEPTED),
				flipping("E2", Gate.HARD_RULE, Decision.REJECTED)), new DecisionPrecedence());
		SweepRow low = row(rows, 0.80, 0.80, 0.80, 0.70);
		assertThat(low.decisionAgreement().get(Gate.STANDARD)).isEqualTo(0.0);
		assertThat(low.decisionAgreement().get(Gate.HARD_RULE)).isEqualTo(100.0);
		assertThat(low.decisionAgreement()).doesNotContainKey(Gate.INJECTION);
	}

	@Test
	void bestCombinationsKeepHardRuleAndInjectionAtHundredPercent() {
		List<SweepRow> rows = ThresholdSweep.run(List.of(flipping("E1", Gate.STANDARD, Decision.ACCEPTED),
				flipping("E2", Gate.HARD_RULE, Decision.REJECTED)), new DecisionPrecedence());
		// E2 (HARD_RULE) expects REJECTED, which this synthetic input yields only while the J4 ask is confident
		// (t4 <= 0.70); the helper must return only rows that keep HARD_RULE at 100 %.
		List<SweepRow> best = ThresholdSweep.best(rows, 10, new Thresholds(0.8, 0.8, 0.8, 0.8));
		assertThat(best).hasSizeLessThanOrEqualTo(10).isNotEmpty();
		assertThat(best).allSatisfy(r -> assertThat(r.decisionAgreement().get(Gate.HARD_RULE)).isEqualTo(100.0));
		assertThat(best).allSatisfy(r -> assertThat(r.j4()).isLessThanOrEqualTo(0.70));
	}

	@Test
	void currentRowIsFoundByThresholds() {
		List<SweepRow> rows = ThresholdSweep.run(List.of(flipping("E1", Gate.STANDARD, Decision.ACCEPTED)),
				new DecisionPrecedence());
		SweepRow current = ThresholdSweep.find(rows, new Thresholds(0.8, 0.8, 0.8, 0.8));
		assertThat(current).isNotNull();
		assertThat(current.j4()).isEqualTo(0.80);
	}

	private static SweepRow row(List<SweepRow> rows, double j1, double j2, double j3, double j4) {
		return rows.stream().filter(r -> r.j1() == j1 && r.j2() == j2 && r.j3() == j3 && r.j4() == j4).findFirst()
				.orElseThrow();
	}
}
