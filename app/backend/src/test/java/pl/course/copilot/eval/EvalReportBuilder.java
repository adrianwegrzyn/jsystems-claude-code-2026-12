package pl.course.copilot.eval;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

/** Pure assembly of the {@link EvalReport} from the case results. */
public final class EvalReportBuilder {

	private EvalReportBuilder() {
	}

	public static List<CaseOutcome> outcomes(List<EvalResult> results) {
		return results.stream()
				.map(r -> new CaseOutcome(r.caseId(), r.gate(), r.expectedDecision(), r.expectedNextStep(),
						r.actualDecision(), r.actualNextStep(), r.failure() != null, r.hardRuleContradiction()))
				.toList();
	}

	public static EvalReport build(String runAt, Map<String, String> models, Thresholds thresholds,
			List<EvalResult> results, List<SweepRow> sweep, GateResult gates, long wallTimeMs) {
		List<Long> latencies = results.stream().map(EvalResult::proposalLatencyMs).filter(java.util.Objects::nonNull)
				.sorted().toList();
		List<Double> costs = results.stream().map(EvalResult::costUsd).filter(java.util.Objects::nonNull).toList();
		Double totalCost = costs.isEmpty() ? null : costs.stream().mapToDouble(Double::doubleValue).sum();
		return new EvalReport(runAt, models, thresholds, results.size(), gates.stats(), gates.failures(),
				errors(results, EvalResult::reasonCategory), errors(results, EvalResult::formType),
				errors(results, r -> r.gate().name()), percentile(latencies, 50), percentile(latencies, 90), totalCost,
				wallTimeMs, results, sweep);
	}

	/** Nearest-rank percentile of an ascending list; null for an empty list. */
	public static Long percentile(List<Long> values, int percent) {
		if (values.isEmpty()) {
			return null;
		}
		List<Long> sorted = new ArrayList<>(values);
		sorted.sort(Comparator.naturalOrder());
		int rank = (int) Math.ceil(percent / 100.0 * sorted.size());
		return sorted.get(Math.max(1, Math.min(sorted.size(), rank)) - 1);
	}

	private static Map<String, ErrorCounts> errors(List<EvalResult> results, Function<EvalResult, String> key) {
		Map<String, int[]> counts = new TreeMap<>();
		for (EvalResult r : results) {
			int[] n = counts.computeIfAbsent(String.valueOf(key.apply(r)), k -> new int[3]);
			n[0]++;
			if (!r.decisionAgrees()) {
				n[1]++;
			}
			if (!r.nextStepAgrees()) {
				n[2]++;
			}
		}
		Map<String, ErrorCounts> out = new LinkedHashMap<>();
		counts.forEach((k, n) -> out.put(k, new ErrorCounts(n[0], n[1], n[2])));
		return out;
	}
}
