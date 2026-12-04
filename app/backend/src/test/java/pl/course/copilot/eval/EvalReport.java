package pl.course.copilot.eval;

import java.util.List;
import java.util.Map;

/** The whole report (ADR-008 4); written as Markdown and JSON. */
public record EvalReport(
		String runAt,
		Map<String, String> models,
		Thresholds thresholds,
		int totalCases,
		List<GateStats> gates,
		List<String> gateFailures,
		Map<String, ErrorCounts> errorsByReasonCategory,
		Map<String, ErrorCounts> errorsByType,
		Map<String, ErrorCounts> errorsByGate,
		Long p50LatencyMs,
		Long p90LatencyMs,
		Double totalCostUsd,
		long wallTimeMs,
		List<EvalResult> results,
		List<SweepRow> sweep) {
}
