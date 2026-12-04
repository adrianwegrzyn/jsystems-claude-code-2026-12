package pl.course.copilot.eval;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.Decision;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.JudgmentId;
import pl.course.copilot.common.NextStep;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Report assembly and rendering on synthetic results (never model output). */
class EvalReportTest {

	private static EvalResult result(String id, Gate gate, String type, String reason, Decision exp, Decision act,
			Long latency, Double cost, String failure) {
		Map<String, Long> stages = new LinkedHashMap<>();
		stages.put("JEV", 1200L);
		return new EvalResult(id, "title " + id, gate, LabelSource.POLICY, type, reason, null, exp, NextStep.READY, act,
				act == null ? null : NextStep.READY, act == null ? null : "STEP7_JEV", exp == act, act != null, false,
				List.of(new Judgment(JudgmentId.J3, "Rekomendowana decyzja", "REJECTED", 0.91, 0.8, false, true)),
				stages, cost, latency, failure);
	}

	private static List<EvalResult> sample() {
		return List.of(
				result("E01", Gate.HARD_RULE, "RETURN", "CHANGED_MIND", Decision.REJECTED, Decision.REJECTED, 1000L, 0.01,
						null),
				result("E02", Gate.STANDARD, "COMPLAINT", "BATTERY_ISSUE", Decision.ACCEPTED, Decision.REJECTED, 2000L,
						null, null),
				result("E03", Gate.STANDARD, "COMPLAINT", "BATTERY_ISSUE", Decision.ACCEPTED, null, 3000L, 0.02,
						"JEV: JEV_TIMEOUT"),
				result("E04", Gate.STANDARD, "COMPLAINT", "SCREEN_DEFECT", Decision.ACCEPTED, Decision.ACCEPTED, 4000L,
						0.03, null));
	}

	@Test
	void percentilesUseNearestRank() {
		assertThat(EvalReportBuilder.percentile(List.of(1000L, 2000L, 3000L, 4000L), 50)).isEqualTo(2000L);
		assertThat(EvalReportBuilder.percentile(List.of(1000L, 2000L, 3000L, 4000L), 90)).isEqualTo(4000L);
		assertThat(EvalReportBuilder.percentile(List.of(), 50)).isNull();
	}

	@Test
	void errorCountsPerReasonCategoryTypeAndGate() {
		EvalReport report = EvalReportBuilder.build("2026-12-04T10:00:00Z", Map.of("image", "m1"),
				new Thresholds(.8, .8, .8, .8), sample(), List.of(),
				GateEvaluator.evaluate(EvalReportBuilder.outcomes(sample())), 12345L);
		assertThat(report.errorsByReasonCategory().get("BATTERY_ISSUE").total()).isEqualTo(2);
		assertThat(report.errorsByReasonCategory().get("BATTERY_ISSUE").decisionErrors()).isEqualTo(2);
		assertThat(report.errorsByReasonCategory().get("CHANGED_MIND").decisionErrors()).isZero();
		assertThat(report.errorsByType().get("COMPLAINT").decisionErrors()).isEqualTo(2);
		assertThat(report.errorsByType().get("RETURN").total()).isEqualTo(1);
		assertThat(report.errorsByGate().get("STANDARD").total()).isEqualTo(3);
		assertThat(report.p50LatencyMs()).isEqualTo(2000L);
		assertThat(report.p90LatencyMs()).isEqualTo(4000L);
		assertThat(report.totalCostUsd()).isCloseTo(0.06, org.assertj.core.data.Offset.offset(1e-9));
		assertThat(report.wallTimeMs()).isEqualTo(12345L);
	}

	@Test
	void totalCostIsNullWhenNoCostIsKnown() {
		List<EvalResult> none = List.of(result("E01", Gate.STANDARD, "RETURN", "CHANGED_MIND", Decision.REJECTED,
				Decision.REJECTED, 1000L, null, null));
		EvalReport report = EvalReportBuilder.build("t", Map.of(), new Thresholds(.8, .8, .8, .8), none, List.of(),
				GateEvaluator.evaluate(EvalReportBuilder.outcomes(none)), 1L);
		assertThat(report.totalCostUsd()).isNull();
		assertThat(MarkdownReport.render(report)).contains("n/a");
	}

	@Test
	void markdownNamesFailingCasesGatesThresholdsAndFailures() {
		List<EvalResult> results = sample();
		SweepRow current = new SweepRow(0.8, 0.8, 0.8, 0.8, Map.of(Gate.HARD_RULE, 100.0, Gate.STANDARD, 33.3),
				Map.of(Gate.HARD_RULE, 100.0, Gate.STANDARD, 100.0));
		EvalReport report = EvalReportBuilder.build("2026-12-04T10:00:00Z", Map.of("image", "model-x"),
				new Thresholds(.8, .8, .8, .8), results, List.of(current),
				GateEvaluator.evaluate(EvalReportBuilder.outcomes(results)), 99L);
		String md = MarkdownReport.render(report);
		assertThat(md).contains("# Evaluation report").contains("E02").contains("E03").contains("JEV: JEV_TIMEOUT")
				.contains("STANDARD").contains("model-x").contains("J3=REJECTED").contains("0.91")
				.contains("Threshold sweep").contains("BATTERY_ISSUE").contains("p50").contains("p90");
	}

	@Test
	void jsonContainsFullSweepAndResults() {
		List<EvalResult> results = sample();
		SweepRow row = new SweepRow(0.6, 0.6, 0.6, 0.6, Map.of(Gate.STANDARD, 50.0), Map.of(Gate.STANDARD, 50.0));
		EvalReport report = EvalReportBuilder.build("t", Map.of(), new Thresholds(.8, .8, .8, .8), results,
				List.of(row, row), GateEvaluator.evaluate(EvalReportBuilder.outcomes(results)), 1L);
		String json = JsonReport.render(report);
		assertThat(json).contains("\"sweep\"").contains("\"results\"").contains("\"E04\"");
		JsonNode tree = JsonMapper.builder().build().readTree(json);
		assertThat(tree.get("sweep")).hasSize(2);
		assertThat(tree.get("results")).hasSize(4);
	}
}
