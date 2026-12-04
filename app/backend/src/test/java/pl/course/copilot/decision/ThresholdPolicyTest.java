package pl.course.copilot.decision;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.AppliedThresholds;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.JudgmentId;

class ThresholdPolicyTest {

	private final ThresholdPolicy policy = new ThresholdPolicy(0.7, 0.8, 0.9, 1.0);

	@Test
	void fromAppliedThresholdsAndPerJudgmentLookup() {
		ThresholdPolicy p = ThresholdPolicy.from(new AppliedThresholds(0.7, 0.8, 0.9, 1.0, Instant.EPOCH));

		assertThat(p).isEqualTo(policy);
		assertThat(p.judgmentThreshold(JudgmentId.J1)).isEqualTo(0.7);
		assertThat(p.judgmentThreshold(JudgmentId.J2)).isEqualTo(0.8);
		assertThat(p.judgmentThreshold(JudgmentId.J3)).isEqualTo(0.9);
		assertThat(p.judgmentThreshold(JudgmentId.J4)).isEqualTo(1.0);
	}

	@Test
	void equalityPassesBelowIsLow() {
		assertThat(policy.isLow(0.8, JudgmentId.J2)).isFalse();
		assertThat(policy.isLow(0.7999, JudgmentId.J2)).isTrue();
		assertThat(policy.isLow(1.0, JudgmentId.J4)).isFalse();
		assertThat(policy.isLow(0.99, JudgmentId.J4)).isTrue();
	}

	@Test
	void judgmentFactoryFillsThresholdAndLowConfidence() {
		Judgment low = policy.judgment(JudgmentId.J3, "ACCEPTED", 0.85, true);
		Judgment ok = policy.judgment(JudgmentId.J3, "ACCEPTED", 0.9, false);

		assertThat(low.threshold()).isEqualTo(0.9);
		assertThat(low.lowConfidence()).isTrue();
		assertThat(ok.lowConfidence()).isFalse();
		assertThat(ok.applicable()).isFalse();
	}

	@Test
	void thresholdsMustBeInZeroExclusiveToOneInclusive() {
		for (double bad : new double[] {0.0, -0.1, 1.01, Double.NaN}) {
			assertThatThrownBy(() -> new ThresholdPolicy(bad, 0.8, 0.8, 0.8)).isInstanceOf(IllegalArgumentException.class);
			assertThatThrownBy(() -> new ThresholdPolicy(0.8, 0.8, 0.8, bad)).isInstanceOf(IllegalArgumentException.class);
		}
	}
}
