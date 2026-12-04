package pl.course.copilot.analytics.intent;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** AC-52: deterministic "pokaż SQL" intent, diacritics-insensitive, with negatives. */
class ShowSqlIntentTest {

	private final ShowSqlIntent intent = new ShowSqlIntent();

	@ParameterizedTest
	@ValueSource(strings = {
			"Pokaż SQL",
			"pokaz sql",
			"POKAŻ SQL.",
			"Pokaż zapytanie",
			"pokaz zapytanie",
			"Jakie zapytanie?",
			"jaki SQL?"})
	void showSqlRequestsMatch(String message) {
		assertThat(intent.matches(message)).isTrue();
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"Ile zapytań klientów było w marcu?",
			"Jakie zapytania klientów były w marcu?",
			"Pokaż zapytania klientów z marca",
			"Pokaż wykres reklamacji",
			"Ile reklamacji było w marcu?"})
	void unrelatedQuestionsDoNotMatch(String message) {
		assertThat(intent.matches(message)).isFalse();
	}

	@Test
	void noQueryReplyIsTheSpecifiedConstant() {
		assertThat(ShowSqlIntent.NO_QUERY_REPLY).isEqualTo("W tej rozmowie nie wykonano jeszcze zapytania.");
	}
}
