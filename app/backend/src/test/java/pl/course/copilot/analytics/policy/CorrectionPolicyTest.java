package pl.course.copilot.analytics.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import pl.course.copilot.analytics.policy.CorrectionPolicy.Outcome;

/** ADR-006 3.4 steps 4-5 and AC-57: at most 1 + maxCorrections executions per user turn. */
class CorrectionPolicyTest {

	private static final String NO_COLUMN = "Zapytanie odwołuje się do nieistniejącej kolumny c";
	private static final String TIMEOUT = "Zapytanie przekroczyło limit czasu";

	@Test
	void successFirstEndsTheLoop() {
		CorrectionPolicy policy = new CorrectionPolicy(2);

		policy.recordExecution(Outcome.SUCCESS, null);

		assertThat(policy.succeeded()).isTrue();
		assertThat(policy.mayContinue()).isFalse();
		assertThat(policy.isExhausted()).isFalse();
		assertThat(policy.executions()).isEqualTo(1);
	}

	@Test
	void threeFailuresExhaustTheBudgetAndTheFinalMessageCarriesTheLastError() {
		CorrectionPolicy policy = new CorrectionPolicy(2);

		policy.recordExecution(Outcome.FAILED, "Zapytanie odwołuje się do nieistniejącej tabeli x");
		policy.recordExecution(Outcome.FAILED, NO_COLUMN);
		assertThat(policy.mayContinue()).isTrue();
		assertThat(policy.isExhausted()).isFalse();

		policy.recordExecution(Outcome.FAILED, NO_COLUMN);

		assertThat(policy.mayContinue()).isFalse();
		assertThat(policy.isExhausted()).isTrue();
		assertThat(policy.succeeded()).isFalse();
		assertThat(policy.executions()).isEqualTo(3);
		assertThat(policy.finalMessage())
				.isEqualTo("Nie udało się odpowiedzieć na pytanie. Ostatni błąd: " + NO_COLUMN);
	}

	@Test
	void failureThenSuccessEndsWithSuccess() {
		CorrectionPolicy policy = new CorrectionPolicy(2);

		policy.recordExecution(Outcome.FAILED, NO_COLUMN);
		assertThat(policy.mayContinue()).isTrue();
		policy.recordExecution(Outcome.SUCCESS, null);

		assertThat(policy.succeeded()).isTrue();
		assertThat(policy.mayContinue()).isFalse();
		assertThat(policy.isExhausted()).isFalse();
		assertThat(policy.executions()).isEqualTo(2);
	}

	@Test
	void rejectionCountsAsAFailedExecution() {
		CorrectionPolicy policy = new CorrectionPolicy(2);

		policy.recordExecution(Outcome.REJECTED, "Zapytanie musi być zapytaniem SELECT");
		policy.recordExecution(Outcome.FAILED, TIMEOUT);
		policy.recordExecution(Outcome.REJECTED, "Zapytanie musi być zapytaniem SELECT");

		assertThat(policy.isExhausted()).isTrue();
		assertThat(policy.finalMessage()).endsWith("Ostatni błąd: Zapytanie musi być zapytaniem SELECT");
	}

	@Test
	void maxCorrectionsZeroAllowsOneExecutionOnly() {
		CorrectionPolicy policy = new CorrectionPolicy(0);

		assertThat(policy.maxExecutions()).isEqualTo(1);
		policy.recordExecution(Outcome.FAILED, TIMEOUT);

		assertThat(policy.isExhausted()).isTrue();
		assertThat(policy.mayContinue()).isFalse();
	}

	@Test
	void maxCorrectionsFourAllowsFiveExecutions() {
		CorrectionPolicy policy = new CorrectionPolicy(4);

		assertThat(policy.maxExecutions()).isEqualTo(5);
		for (int i = 0; i < 4; i++) {
			policy.recordExecution(Outcome.FAILED, TIMEOUT);
			assertThat(policy.mayContinue()).isTrue();
		}
		policy.recordExecution(Outcome.FAILED, TIMEOUT);

		assertThat(policy.isExhausted()).isTrue();
		assertThat(policy.executions()).isEqualTo(5);
	}

	@Test
	void executionAfterSuccessOrExhaustionIsRejected() {
		CorrectionPolicy succeeded = new CorrectionPolicy(2);
		succeeded.recordExecution(Outcome.SUCCESS, null);
		assertThatThrownBy(() -> succeeded.recordExecution(Outcome.FAILED, TIMEOUT))
				.isInstanceOf(IllegalStateException.class);

		CorrectionPolicy exhausted = new CorrectionPolicy(0);
		exhausted.recordExecution(Outcome.FAILED, TIMEOUT);
		assertThatThrownBy(() -> exhausted.recordExecution(Outcome.SUCCESS, null))
				.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void finalMessageIsOnlyAvailableWhenExhausted() {
		CorrectionPolicy policy = new CorrectionPolicy(2);
		policy.recordExecution(Outcome.FAILED, NO_COLUMN);

		assertThatThrownBy(policy::finalMessage).isInstanceOf(IllegalStateException.class);
	}
}
