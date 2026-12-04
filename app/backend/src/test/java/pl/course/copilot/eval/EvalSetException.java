package pl.course.copilot.eval;

import java.util.List;

/** The evaluation set is incomplete or inconsistent; raised before any model call. */
public class EvalSetException extends RuntimeException {

	private final List<String> problems;

	public EvalSetException(List<String> problems) {
		super("Evaluation set is invalid:\n - " + String.join("\n - ", problems));
		this.problems = List.copyOf(problems);
	}

	public EvalSetException(String problem) {
		this(List.of(problem));
	}

	public List<String> problems() {
		return problems;
	}
}
