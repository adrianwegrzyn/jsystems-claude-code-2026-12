package pl.course.copilot.eval;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import pl.course.copilot.common.Judgment;

/** {@code eval-report.md}: the human-readable report (AC-47). */
public final class MarkdownReport {

	private MarkdownReport() {
	}

	public static String render(EvalReport r) {
		StringBuilder sb = new StringBuilder();
		sb.append("# Evaluation report\n\n");
		sb.append("Run at ").append(r.runAt()).append(", ").append(r.totalCases()).append(" cases, wall time ")
				.append(r.wallTimeMs() / 1000).append(" s.\n\n");

		sb.append("## Gates\n\n");
		if (r.gateFailures().isEmpty()) {
			sb.append("**All gates passed.**\n\n");
		}
		else {
			sb.append("**GATES FAILED:**\n\n");
			r.gateFailures().forEach(f -> sb.append("- ").append(f).append('\n'));
			sb.append('\n');
		}
		sb.append("| Gate | Cases | Decision agreement | Next-step agreement | Required |\n|---|---|---|---|---|\n");
		for (GateStats g : r.gates()) {
			sb.append("| ").append(g.gate()).append(" | ").append(g.total()).append(" | ")
					.append(pct(g.decisionPct(), g.decisionAgreed(), g.total())).append(" | ")
					.append(pct(g.nextStepPct(), g.nextStepAgreed(), g.total())).append(" | ")
					.append(g.gate() == Gate.STANDARD ? "decision >= 90%, next step reported only"
							: "decision 100%, next step 100%")
					.append(" |\n");
		}

		sb.append("\n## Thresholds and models\n\n");
		Thresholds t = r.thresholds();
		sb.append(String.format(Locale.ROOT, "Thresholds used: J1 %.2f, J2 %.2f, J3 %.2f, J4 %.2f.\n\n", t.j1(), t.j2(),
				t.j3(), t.j4()));
		r.models().forEach((k, v) -> sb.append("- ").append(k).append(": ").append(v).append('\n'));

		sb.append("\n## Totals\n\n");
		sb.append("- Proposal latency (submit to done): p50 ").append(ms(r.p50LatencyMs())).append(", p90 ")
				.append(ms(r.p90LatencyMs())).append('\n');
		sb.append("- Total cost: ").append(r.totalCostUsd() == null ? "n/a"
				: String.format(Locale.ROOT, "%.4f USD", r.totalCostUsd())).append('\n');
		sb.append("- Wall time: ").append(r.wallTimeMs() / 1000).append(" s\n");

		sb.append("\n## Errors per reason category\n\n");
		errors(sb, "Reason category", r.errorsByReasonCategory());
		sb.append("\n## Errors per case type\n\n");
		errors(sb, "Type", r.errorsByType());
		sb.append("\n## Errors per gate\n\n");
		errors(sb, "Gate", r.errorsByGate());

		sb.append("\n## Cases\n\n");
		sb.append("| Case | Gate | Expected | Actual | Reason code | Judgments | Stage latency (ms) | Cost (USD) | Failure |\n");
		sb.append("|---|---|---|---|---|---|---|---|---|\n");
		for (EvalResult e : r.results()) {
			boolean ok = e.decisionAgrees() && e.failure() == null;
			sb.append("| ").append(ok ? "" : "**").append(e.caseId()).append(ok ? "" : "** (disagrees)").append(" | ")
					.append(e.gate()).append(" | ").append(e.expectedDecision()).append(" / ").append(e.expectedNextStep())
					.append(" | ").append(e.actualDecision()).append(" / ").append(e.actualNextStep())
					.append(e.nextStepAgrees() ? "" : " (next step differs)").append(" | ")
					.append(e.reasonCode() == null ? "-" : e.reasonCode()).append(" | ").append(judgments(e.judgments()))
					.append(" | ").append(stages(e.stageLatenciesMs())).append(" | ")
					.append(e.costUsd() == null ? "n/a" : String.format(Locale.ROOT, "%.4f", e.costUsd())).append(" | ")
					.append(e.failure() == null ? "" : e.failure()).append(" |\n");
		}

		sb.append("\n## Threshold sweep\n\n");
		sb.append("Precedence recomputed in-process from this run's judgments, thresholds 0.60-0.95 in steps of 0.05 per ")
				.append("judgment (").append(r.sweep().size()).append(" combinations, full table in eval-report.json). ")
				.append("Pipeline-failed cases replay with their stored (partial) judgments.\n\n");
		sb.append("| | J1 | J2 | J3 | J4 | HARD_RULE dec | INJECTION dec | STANDARD dec | STANDARD next |\n");
		sb.append("|---|---|---|---|---|---|---|---|---|\n");
		SweepRow current = ThresholdSweep.find(r.sweep(), r.thresholds());
		if (current == null) {
			sb.append("\nThe current thresholds are not on the sweep grid.\n");
		}
		else {
			sweepRow(sb, "current", current);
		}
		List<SweepRow> best = ThresholdSweep.best(r.sweep(), 10, r.thresholds());
		int i = 1;
		for (SweepRow row : best) {
			sweepRow(sb, "best " + i++, row);
		}
		if (best.isEmpty()) {
			sb.append("\nNo combination keeps HARD_RULE and INJECTION at 100%.\n");
		}
		sb.append("\nBest = HARD_RULE and INJECTION decision agreement 100%, then STANDARD decision agreement, then the next-step ")
				.append("agreement summed over the gates, then the distance to the current thresholds.\n");
		return sb.toString();
	}

	private static void sweepRow(StringBuilder sb, String label, SweepRow row) {
		sb.append("| ").append(label).append(String.format(Locale.ROOT, " | %.2f | %.2f | %.2f | %.2f | ", row.j1(), row.j2(),
				row.j3(), row.j4())).append(gateValue(row.decisionAgreement(), Gate.HARD_RULE)).append(" | ")
				.append(gateValue(row.decisionAgreement(), Gate.INJECTION)).append(" | ")
				.append(gateValue(row.decisionAgreement(), Gate.STANDARD)).append(" | ")
				.append(gateValue(row.nextStepAgreement(), Gate.STANDARD)).append(" |\n");
	}

	private static String gateValue(Map<Gate, Double> map, Gate gate) {
		Double v = map.get(gate);
		return v == null ? "-" : String.format(Locale.ROOT, "%.1f%%", v);
	}

	private static void errors(StringBuilder sb, String title, Map<String, ErrorCounts> map) {
		sb.append("| ").append(title).append(" | Cases | Decision errors | Next-step errors |\n|---|---|---|---|\n");
		map.forEach((k, v) -> sb.append("| ").append(k).append(" | ").append(v.total()).append(" | ")
				.append(v.decisionErrors()).append(" | ").append(v.nextStepErrors()).append(" |\n"));
	}

	private static String pct(double pct, int agreed, int total) {
		return String.format(Locale.ROOT, "%.1f%% (%d/%d)", pct, agreed, total);
	}

	private static String ms(Long v) {
		return v == null ? "n/a" : v + " ms";
	}

	private static String judgments(List<Judgment> list) {
		if (list == null || list.isEmpty()) {
			return "-";
		}
		return list.stream().map(j -> String.format(Locale.ROOT, "%s=%s (%.2f)", j.id(), j.value(), j.probability()))
				.collect(Collectors.joining("<br>"));
	}

	private static String stages(Map<String, Long> latencies) {
		if (latencies == null || latencies.isEmpty()) {
			return "-";
		}
		return latencies.entrySet().stream().map(e -> e.getKey() + " " + e.getValue()).collect(Collectors.joining("<br>"));
	}
}
