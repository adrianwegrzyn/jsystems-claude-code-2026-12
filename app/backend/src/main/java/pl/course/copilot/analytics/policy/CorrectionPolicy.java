package pl.course.copilot.analytics.policy;

import java.util.Objects;

/**
 * Execution budget of one user turn, ADR-006 3.4 steps 4-5 and AC-57. At most {@code 1 + maxCorrections} executions
 * are allowed. A success ends the loop. A rejection by the guard counts as a failed execution (section 3.2).
 * Create one instance per user turn.
 */
public final class CorrectionPolicy {

	static final String FINAL_MESSAGE_PREFIX = "Nie udało się odpowiedzieć na pytanie. Ostatni błąd: ";

	public enum Outcome { SUCCESS, FAILED, REJECTED }

	private final int maxCorrections;
	private int executions;
	private boolean success;
	private String lastError;

	public CorrectionPolicy(int maxCorrections) {
		if (maxCorrections < 0) {
			throw new IllegalArgumentException("maxCorrections must be 0 or more, was " + maxCorrections);
		}
		this.maxCorrections = maxCorrections;
	}

	/** Records one execution. {@code plainError} is required for FAILED and REJECTED outcomes. */
	public void recordExecution(Outcome outcome, String plainError) {
		Objects.requireNonNull(outcome, "outcome");
		if (!mayContinue()) {
			throw new IllegalStateException("No further execution is allowed in this user turn");
		}
		executions++;
		if (outcome == Outcome.SUCCESS) {
			success = true;
			return;
		}
		if (plainError == null || plainError.isBlank()) {
			throw new IllegalArgumentException("A failed or rejected execution needs a plain-language error");
		}
		lastError = plainError;
	}

	public int maxExecutions() {
		return 1 + maxCorrections;
	}

	public int executions() {
		return executions;
	}

	public boolean mayContinue() {
		return !success && executions < maxExecutions();
	}

	public boolean succeeded() {
		return success;
	}

	public boolean isExhausted() {
		return !success && executions >= maxExecutions();
	}

	/** The reply after the budget is used up, built from the last plain-language error. */
	public String finalMessage() {
		if (!isExhausted()) {
			throw new IllegalStateException("The final message exists only after the budget is exhausted");
		}
		return FINAL_MESSAGE_PREFIX + lastError;
	}
}
