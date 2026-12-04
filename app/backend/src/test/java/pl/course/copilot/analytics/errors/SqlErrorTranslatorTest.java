package pl.course.copilot.analytics.errors;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * ADR-006 section 3 SqlErrorTranslator. The driver inputs are verbatim getMessage() output captured on
 * 2026-12-04 from sqlite-jdbc 3.53.4.0 (SQLite 3.53.4) on jdbc:sqlite::memory:, by a throwaway program
 * outside the source tree. The interrupted case used Statement.cancel() on a recursive CTE.
 */
class SqlErrorTranslatorTest {

	private static final String GENERIC = "Nie udało się wykonać zapytania.";

	private final SqlErrorTranslator translator = new SqlErrorTranslator();

	@Test
	void noSuchColumnNamesTheColumn() {
		assertThat(translator.translate("[SQLITE_ERROR] SQL error or missing database (no such column: foo)"))
				.isEqualTo("Zapytanie odwołuje się do nieistniejącej kolumny foo");
	}

	@Test
	void noSuchTableNamesTheTable() {
		assertThat(translator.translate("[SQLITE_ERROR] SQL error or missing database (no such table: nosuch)"))
				.isEqualTo("Zapytanie odwołuje się do nieistniejącej tabeli nosuch");
	}

	@Test
	void syntaxErrorIsTranslated() {
		assertThat(translator.translate("[SQLITE_ERROR] SQL error or missing database (near \"FROM\": syntax error)"))
				.isEqualTo("Błąd składni zapytania");
	}

	@Test
	void interruptedIsTheTimeoutMessage() {
		assertThat(translator.translate(
				"[SQLITE_INTERRUPT] Operation terminated by sqlite3_interrupt() (interrupted)"))
				.isEqualTo("Zapytanie przekroczyło limit czasu");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"[SQLITE_ERROR] SQL error or missing database (ambiguous column name: a)",
			"[SQLITE_ERROR] SQL error or missing database (no such function: frobnicate)"})
	void anythingElseGetsTheGenericMessageWithoutRawDriverText(String driverMessage) {
		String plain = translator.translate(driverMessage);

		assertThat(plain).isEqualTo(GENERIC);
		assertThat(plain).doesNotContain("SQLITE").doesNotContain("SQL error").doesNotContain("ambiguous")
				.doesNotContain("frobnicate");
	}

	@Test
	void nullOrBlankDriverMessageGetsTheGenericMessage() {
		assertThat(translator.translate(null)).isEqualTo(GENERIC);
		assertThat(translator.translate("  ")).isEqualTo(GENERIC);
	}
}
