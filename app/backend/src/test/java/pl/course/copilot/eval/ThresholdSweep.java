package pl.course.copilot.eval;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.decision.DecisionPrecedence;
import pl.course.copilot.decision.PrecedenceInput;

/**
 * Threshold sweep (ADR-008 3.3): the precedence recomputed in-process from the run's own judgments for every
 * combination of 0.60..0.95 (step 0.05) per judgment. Nothing is stored for later runs.
 */
public final class ThresholdSweep {

	public static final List<Double> VALUES = List.of(0.60, 0.65, 0.70, 0.75, 0.80, 0.85, 0.90, 0.95);

	private ThresholdSweep() {
	}

	public static List<SweepRow> run(List<SweepCase> cases, DecisionPrecedence precedence) {
		List<SweepRow> rows = new ArrayList<>(VALUES.size() * VALUES.size() * VALUES.size() * VALUES.size());
		for (double t1 : VALUES) {
			for (double t2 : VALUES) {
				for (double t3 : VALUES) {
					for (double t4 : VALUES) {
						rows.add(evaluate(cases, precedence, new Thresholds(t1, t2, t3, t4)));
					}
				}
			}
		}
		return rows;
	}

	/** One row for any thresholds (also for values that are not on the grid). */
	public static SweepRow evaluate(List<SweepCase> cases, DecisionPrecedence precedence, Thresholds t) {
		Map<Gate, int[]> counts = new EnumMap<>(Gate.class); // total, decision agreed, next step agreed
		for (SweepCase c : cases) {
			Proposal p = replay(c, precedence, t);
			int[] n = counts.computeIfAbsent(c.gate(), g -> new int[3]);
			n[0]++;
			if (p.decision() != null && p.decision() == c.expectedDecision()) {
				n[1]++;
			}
			if (p.nextStep() != null && p.nextStep() == c.expectedNextStep()) {
				n[2]++;
			}
		}
		Map<Gate, Double> decision = new EnumMap<>(Gate.class);
		Map<Gate, Double> next = new EnumMap<>(Gate.class);
		counts.forEach((gate, n) -> {
			decision.put(gate, 100.0 * n[1] / n[0]);
			next.put(gate, 100.0 * n[2] / n[0]);
		});
		return new SweepRow(t.j1(), t.j2(), t.j3(), t.j4(), decision, next);
	}

	/** The final proposal of one case under other thresholds: steps 1-7 from the input, then the agent reading. */
	public static Proposal replay(SweepCase c, DecisionPrecedence precedence, Thresholds t) {
		PrecedenceInput in = c.input();
		List<Judgment> judgments = in.judgments() == null ? null
				: in.judgments().stream().map(j -> withThreshold(j, t)).toList();
		PrecedenceInput replayed = new PrecedenceInput(in.caseType(), in.reasonCategory(), in.rules(), judgments,
				in.image(), in.injectionDetected(), in.modelStageFailed());
		return precedence.applyAgentReading(precedence.decide(replayed), c.agentAgrees(), c.agentInjectionSuspected());
	}

	private static Judgment withThreshold(Judgment j, Thresholds t) {
		double threshold = switch (j.id()) {
			case J1 -> t.j1();
			case J2 -> t.j2();
			case J3 -> t.j3();
			case J4 -> t.j4();
		};
		return new Judgment(j.id(), j.labelPl(), j.value(), j.probability(), threshold,
				!(j.probability() >= threshold), j.applicable());
	}

	public static SweepRow find(List<SweepRow> rows, Thresholds t) {
		return rows.stream()
				.filter(r -> r.j1() == t.j1() && r.j2() == t.j2() && r.j3() == t.j3() && r.j4() == t.j4()).findFirst()
				.orElse(null);
	}

	/**
	 * The best combinations that keep HARD_RULE and INJECTION decision agreement at 100 %. Order: STANDARD decision
	 * agreement (high first), then the sum of next-step agreement over all gates (high first), then the distance to
	 * the current thresholds (near first), then the thresholds themselves (ascending) for a stable order.
	 */
	public static List<SweepRow> best(List<SweepRow> rows, int limit, Thresholds current) {
		Comparator<SweepRow> order = Comparator
				.comparingDouble((SweepRow r) -> -r.decisionAgreement().getOrDefault(Gate.STANDARD, 100.0))
				.thenComparingDouble(r -> -r.nextStepAgreement().values().stream().mapToDouble(Double::doubleValue).sum())
				.thenComparingDouble(r -> Math.abs(r.j1() - current.j1()) + Math.abs(r.j2() - current.j2())
						+ Math.abs(r.j3() - current.j3()) + Math.abs(r.j4() - current.j4()))
				.thenComparingDouble(SweepRow::j1).thenComparingDouble(SweepRow::j2).thenComparingDouble(SweepRow::j3)
				.thenComparingDouble(SweepRow::j4);
		return rows.stream()
				.filter(r -> r.decisionAgreement().getOrDefault(Gate.HARD_RULE, 100.0) == 100.0
						&& r.decisionAgreement().getOrDefault(Gate.INJECTION, 100.0) == 100.0)
				.sorted(order).limit(limit).toList();
	}
}
