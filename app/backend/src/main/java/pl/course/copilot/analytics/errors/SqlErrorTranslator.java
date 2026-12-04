package pl.course.copilot.analytics.errors;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Maps SQLite driver error text to plain Polish (ADR-006 section 3). The raw driver text never reaches the user:
 * anything not recognised gets a generic message.
 */
public final class SqlErrorTranslator {

	static final String GENERIC = "Nie udało się wykonać zapytania.";

	private static final Pattern NO_SUCH_COLUMN = Pattern.compile("no such column: ([^)\\s]+)");
	private static final Pattern NO_SUCH_TABLE = Pattern.compile("no such table: ([^)\\s]+)");
	private static final Pattern SYNTAX_ERROR = Pattern.compile("syntax error");
	private static final Pattern INTERRUPTED = Pattern.compile("SQLITE_INTERRUPT|\\(interrupted\\)");

	public String translate(String driverMessage) {
		if (driverMessage == null || driverMessage.isBlank()) {
			return GENERIC;
		}
		Matcher column = NO_SUCH_COLUMN.matcher(driverMessage);
		if (column.find()) {
			return "Zapytanie odwołuje się do nieistniejącej kolumny " + column.group(1);
		}
		Matcher table = NO_SUCH_TABLE.matcher(driverMessage);
		if (table.find()) {
			return "Zapytanie odwołuje się do nieistniejącej tabeli " + table.group(1);
		}
		if (SYNTAX_ERROR.matcher(driverMessage).find()) {
			return "Błąd składni zapytania";
		}
		if (INTERRUPTED.matcher(driverMessage).find()) {
			return "Zapytanie przekroczyło limit czasu";
		}
		return GENERIC;
	}
}
