package pl.course.copilot.eval;

import java.util.List;

/** Per-gate statistics and the list of gate failures (empty when all gates pass). */
public record GateResult(List<GateStats> stats, List<String> failures) {

	public boolean passed() {
		return failures.isEmpty();
	}
}
