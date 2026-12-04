package pl.course.copilot.llm.jev;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import pl.course.copilot.common.ErrorCode;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.JudgmentId;
import pl.course.copilot.config.AppProperties.Thresholds;
import pl.course.copilot.llm.StageFailure;
import pl.course.copilot.llm.client.JevAnswer;

/** Pure validator: its inputs are hand-built maps shaped like the real answers captured in T12 step 1. */
class JevAnswerValidatorTest {

	private static final Thresholds T = new Thresholds(0.80, 0.80, 0.80, 0.80);

	private static JevAnswer noul(double v) {
		return new JevAnswer("noul", v, null, null, null);
	}

	private static JevAnswer choice(String c, Map<String, Double> p) {
		return new JevAnswer("choice", null, c, 0.31, p);
	}

	private static Map<String, JevAnswer> valid() {
		Map<String, JevAnswer> m = new HashMap<>();
		m.put("j1_known_issue_match", noul(0.14));
		m.put("j2_user_damage", noul(0.95));
		m.put("j3_decision", choice("accepted", Map.of("accepted", 0.54, "rejected", 0.38, "partial_refund", 0.08)));
		m.put("j4_next_step",
				choice("needs_review", Map.of("ready", 0.03, "needs_review", 0.54, "ask_customer", 0.43)));
		return m;
	}

	private static StageFailure fail(Map<String, JevAnswer> answers) {
		return Assertions.assertThrows(StageFailure.class, () -> JevAnswerValidator.validate(answers, true, T));
	}

	@Test
	void validAnswersMapToFourJudgmentsInOrder() {
		List<Judgment> j = JevAnswerValidator.validate(valid(), true, T);
		assertThat(j).extracting(Judgment::id).containsExactly(JudgmentId.J1, JudgmentId.J2, JudgmentId.J3,
				JudgmentId.J4);
		assertThat(j).extracting(Judgment::value).containsExactly("NIE", "TAK", "ACCEPTED", "NEEDS_REVIEW");
		assertThat(j.get(0).probability()).isEqualTo(0.86);
		assertThat(j.get(1).probability()).isEqualTo(0.95);
		assertThat(j.get(2).probability()).isEqualTo(0.54);
		assertThat(j.get(3).probability()).isEqualTo(0.54);
		assertThat(j).extracting(Judgment::lowConfidence).containsExactly(false, false, true, true);
		assertThat(j).extracting(Judgment::threshold).containsOnly(0.80);
		assertThat(j).extracting(Judgment::labelPl).containsExactly(JudgmentId.J1.labelPl(), JudgmentId.J2.labelPl(),
				JudgmentId.J3.labelPl(), JudgmentId.J4.labelPl());
		assertThat(j).extracting(Judgment::applicable).containsOnly(true);
	}

	@Test
	void noulOfExactlyHalfIsTakWithProbabilityHalf() {
		Map<String, JevAnswer> m = valid();
		m.put("j2_user_damage", noul(0.5));
		Judgment j2 = JevAnswerValidator.validate(m, true, T).get(1);
		assertThat(j2.value()).isEqualTo("TAK");
		assertThat(j2.probability()).isEqualTo(0.5);
		assertThat(j2.lowConfidence()).isTrue();
	}

	@Test
	void probabilityEqualToThresholdIsNotLowConfidence() {
		Map<String, JevAnswer> m = valid();
		m.put("j2_user_damage", noul(0.2));
		Judgment j2 = JevAnswerValidator.validate(m, true, T).get(1);
		assertThat(j2.value()).isEqualTo("NIE");
		assertThat(j2.probability()).isEqualTo(0.8);
		assertThat(j2.lowConfidence()).isFalse();
		m.put("j3_decision", choice("rejected", Map.of("rejected", 0.80)));
		assertThat(JevAnswerValidator.validate(m, true, T).get(2).lowConfidence()).isFalse();
	}

	@Test
	void j1IsNotApplicableWhenFlagged() {
		List<Judgment> j = JevAnswerValidator.validate(valid(), false, T);
		assertThat(j.get(0).applicable()).isFalse();
		assertThat(j.get(1).applicable()).isTrue();
	}

	@Test
	void everyMissingKeyFailsClosed() {
		for (String key : List.of("j1_known_issue_match", "j2_user_damage", "j3_decision", "j4_next_step")) {
			Map<String, JevAnswer> m = valid();
			m.remove(key);
			assertThat(fail(m).code()).as(key).isEqualTo(ErrorCode.JEV_INVALID_ANSWER);
		}
		assertThatThrownBy(() -> JevAnswerValidator.validate(null, true, T)).isInstanceOf(StageFailure.class);
		assertThat(fail(Map.of()).code()).isEqualTo(ErrorCode.JEV_INVALID_ANSWER);
	}

	@Test
	void refusalFailsWithJevRefusal() {
		Map<String, JevAnswer> m = valid();
		m.put("j3_decision", new JevAnswer("refusal", null, null, null, null));
		assertThat(fail(m).code()).isEqualTo(ErrorCode.JEV_REFUSAL);
	}

	@Test
	void wrongTypeFails() {
		Map<String, JevAnswer> m = valid();
		m.put("j1_known_issue_match", choice("accepted", Map.of("accepted", 0.9)));
		assertThat(fail(m).code()).isEqualTo(ErrorCode.JEV_INVALID_ANSWER);
		m = valid();
		m.put("j4_next_step", noul(0.5));
		assertThat(fail(m).code()).isEqualTo(ErrorCode.JEV_INVALID_ANSWER);
	}

	@Test
	void noulOutOfRangeOrMissingFails() {
		for (Double bad : new Double[] {1.01, -0.01, null, Double.NaN}) {
			Map<String, JevAnswer> m = valid();
			m.put("j2_user_damage", new JevAnswer("noul", bad, null, null, null));
			assertThat(fail(m).code()).as(String.valueOf(bad)).isEqualTo(ErrorCode.JEV_INVALID_ANSWER);
		}
	}

	@Test
	void probabilityAboveOneFails() {
		Map<String, JevAnswer> m = valid();
		m.put("j3_decision", choice("accepted", Map.of("accepted", 1.2, "rejected", 0.1)));
		assertThat(fail(m).code()).isEqualTo(ErrorCode.JEV_INVALID_ANSWER);
	}

	@Test
	void choiceOutsideTheCriteriaFails() {
		Map<String, JevAnswer> m = valid();
		m.put("j3_decision", choice("escalate", Map.of("escalate", 0.9)));
		assertThat(fail(m).code()).isEqualTo(ErrorCode.JEV_INVALID_ANSWER);
		m = valid();
		m.put("j4_next_step", choice("accepted", Map.of("accepted", 0.9)));
		assertThat(fail(m).code()).isEqualTo(ErrorCode.JEV_INVALID_ANSWER);
	}

	@Test
	void choiceMissingFromProbabilitiesFails() {
		Map<String, JevAnswer> m = valid();
		m.put("j3_decision", choice("accepted", Map.of("rejected", 0.9)));
		assertThat(fail(m).code()).isEqualTo(ErrorCode.JEV_INVALID_ANSWER);
		m.put("j3_decision", choice("accepted", null));
		assertThat(fail(m).code()).isEqualTo(ErrorCode.JEV_INVALID_ANSWER);
		m.put("j3_decision", choice(null, Map.of("accepted", 0.9)));
		assertThat(fail(m).code()).isEqualTo(ErrorCode.JEV_INVALID_ANSWER);
	}
}
