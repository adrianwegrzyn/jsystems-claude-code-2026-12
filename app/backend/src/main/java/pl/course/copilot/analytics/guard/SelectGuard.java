package pl.course.copilot.analytics.guard;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Deterministic, token-level validation of one analytics SQL statement (ADR-006 section 3.2, D-006-1).
 * Pure and stateless: no Spring, no parser library. The read-only data source stays a second barrier.
 */
public class SelectGuard {

	static final int MAX_LENGTH = 5000;

	private static final Set<String> FORBIDDEN_KEYWORDS = Set.of("INSERT", "UPDATE", "DELETE", "REPLACE", "UPSERT",
			"DROP", "ALTER", "CREATE", "ATTACH", "DETACH", "PRAGMA", "VACUUM", "REINDEX", "ANALYZE", "BEGIN", "COMMIT",
			"ROLLBACK", "SAVEPOINT", "RELEASE");

	private static final Set<String> FORBIDDEN_FUNCTIONS = Set.of("load_extension", "readfile", "writefile", "edit",
			"fts3_tokenizer");

	private static final Set<String> DENIED_IDENTIFIERS = Set.of("cases", "case_messages", "case_images", "stage_runs",
			"analytics_sessions", "analytics_messages", "sql_audit_log", "sqlite_master", "sqlite_schema");

	private enum Type { WORD, QUOTED, STRING, NUMBER, PUNCT }

	private record Token(Type type, String text) {
		boolean isWord(String upper) {
			return type == Type.WORD && text.equalsIgnoreCase(upper);
		}

		boolean isPunct(String p) {
			return type == Type.PUNCT && text.equals(p);
		}
	}

	/** Thrown internally for lexical errors; carries the Polish reason. */
	private static final class LexError extends Exception {
		LexError(String reason) {
			super(reason);
		}
	}

	public GuardResult check(String sql) {
		if (sql == null || sql.isBlank()) {
			return GuardResult.reject("Zapytanie jest puste");
		}
		if (sql.length() > MAX_LENGTH) {
			return GuardResult.reject("Zapytanie przekracza " + MAX_LENGTH + " znaków");
		}
		List<Token> tokens;
		try {
			tokens = tokenize(sql);
		} catch (LexError e) {
			return GuardResult.reject(e.getMessage());
		}

		// Rule 2: no ';' except one trailing.
		if (!tokens.isEmpty() && tokens.get(tokens.size() - 1).isPunct(";")) {
			tokens = tokens.subList(0, tokens.size() - 1);
		}
		if (tokens.isEmpty()) {
			return GuardResult.reject("Zapytanie jest puste");
		}
		for (Token t : tokens) {
			if (t.isPunct(";")) {
				return GuardResult.reject("Dozwolone jest tylko jedno zapytanie SELECT");
			}
		}

		// Rule 4: forbidden keywords (unquoted words only).
		for (Token t : tokens) {
			if (t.type() == Type.WORD) {
				String up = t.text().toUpperCase(Locale.ROOT);
				if (FORBIDDEN_KEYWORDS.contains(up)) {
					return GuardResult.reject("Niedozwolone słowo kluczowe: " + up);
				}
			}
		}

		// Rule 3: SELECT, or WITH ... SELECT.
		GuardResult first = checkFirstKeyword(tokens);
		if (first != null) {
			return first;
		}

		// Rule 5: forbidden functions (word followed by '(').
		for (int i = 0; i < tokens.size() - 1; i++) {
			Token t = tokens.get(i);
			if ((t.type() == Type.WORD || t.type() == Type.QUOTED) && tokens.get(i + 1).isPunct("(")) {
				String low = t.text().toLowerCase(Locale.ROOT);
				if (FORBIDDEN_FUNCTIONS.contains(low)) {
					return GuardResult.reject("Niedozwolona funkcja: " + low);
				}
			}
		}

		// Rule 6: denied identifiers, also quoted. SQLite also accepts 'name' as an identifier, so a
		// single-quoted literal that equals a denied name is rejected too.
		for (Token t : tokens) {
			if (t.type() == Type.WORD || t.type() == Type.QUOTED || t.type() == Type.STRING) {
				String low = t.text().trim().toLowerCase(Locale.ROOT);
				if (DENIED_IDENTIFIERS.contains(low)) {
					return GuardResult.reject("Niedozwolona tabela: " + low);
				}
			}
		}
		return GuardResult.accept();
	}

	private GuardResult checkFirstKeyword(List<Token> tokens) {
		Token first = tokens.get(0);
		if (first.isWord("SELECT")) {
			return null;
		}
		if (!first.isWord("WITH")) {
			return GuardResult.reject(
					"Dozwolone jest tylko zapytanie SELECT (lub WITH ... SELECT), a zapytanie zaczyna się od: "
							+ first.text());
		}
		int i = 1;
		if (i < tokens.size() && tokens.get(i).isWord("RECURSIVE")) {
			i++;
		}
		while (true) {
			if (i >= tokens.size() || !isName(tokens.get(i))) {
				return GuardResult.reject("Nieprawidłowa lista WITH: oczekiwano nazwy wyrażenia CTE");
			}
			i++;
			if (i < tokens.size() && tokens.get(i).isPunct("(")) {
				i = skipParens(tokens, i);
				if (i < 0) {
					return GuardResult.reject("Nieprawidłowa lista WITH: niezamknięty nawias");
				}
			}
			if (i >= tokens.size() || !tokens.get(i).isWord("AS")) {
				return GuardResult.reject("Nieprawidłowa lista WITH: oczekiwano AS");
			}
			i++;
			if (i < tokens.size() && tokens.get(i).isWord("NOT")) {
				i++;
			}
			if (i < tokens.size() && tokens.get(i).isWord("MATERIALIZED")) {
				i++;
			}
			if (i >= tokens.size() || !tokens.get(i).isPunct("(")) {
				return GuardResult.reject("Nieprawidłowa lista WITH: oczekiwano nawiasu z zapytaniem");
			}
			i = skipParens(tokens, i);
			if (i < 0) {
				return GuardResult.reject("Nieprawidłowa lista WITH: niezamknięty nawias");
			}
			if (i < tokens.size() && tokens.get(i).isPunct(",")) {
				i++;
				continue;
			}
			break;
		}
		if (i >= tokens.size()) {
			return GuardResult.reject("Po WITH brakuje głównego zapytania SELECT");
		}
		if (!tokens.get(i).isWord("SELECT")) {
			return GuardResult.reject("Po liście WITH dozwolone jest tylko SELECT, a jest: " + tokens.get(i).text());
		}
		return null;
	}

	private static boolean isName(Token t) {
		return t.type() == Type.WORD || t.type() == Type.QUOTED;
	}

	/** Index just after the parenthesis group starting at {@code open}, or -1 when unbalanced. */
	private static int skipParens(List<Token> tokens, int open) {
		int depth = 0;
		for (int i = open; i < tokens.size(); i++) {
			Token t = tokens.get(i);
			if (t.isPunct("(")) {
				depth++;
			} else if (t.isPunct(")")) {
				depth--;
				if (depth == 0) {
					return i + 1;
				}
			}
		}
		return -1;
	}

	private static List<Token> tokenize(String s) throws LexError {
		List<Token> out = new ArrayList<>();
		int n = s.length();
		int i = 0;
		while (i < n) {
			char c = s.charAt(i);
			if (Character.isWhitespace(c)) {
				i++;
			} else if (c == '-' && i + 1 < n && s.charAt(i + 1) == '-') {
				while (i < n && s.charAt(i) != '\n') {
					i++;
				}
			} else if (c == '/' && i + 1 < n && s.charAt(i + 1) == '*') {
				int end = s.indexOf("*/", i + 2);
				if (end < 0) {
					throw new LexError("Niezamknięty komentarz blokowy /* */");
				}
				i = end + 2;
			} else if (c == '\'' || c == '"' || c == '`') {
				int end = closing(s, i, c);
				if (end < 0) {
					if (c == '\'') {
						throw new LexError("Niezamknięty literał tekstowy");
					}
					throw new LexError("Niezamknięty identyfikator w cudzysłowie: " + c);
				}
				String body = s.substring(i + 1, end).replace("" + c + c, "" + c);
				out.add(new Token(c == '\'' ? Type.STRING : Type.QUOTED, body));
				i = end + 1;
			} else if (c == '[') {
				int end = s.indexOf(']', i + 1);
				if (end < 0) {
					throw new LexError("Niezamknięty identyfikator w nawiasach kwadratowych");
				}
				out.add(new Token(Type.QUOTED, s.substring(i + 1, end)));
				i = end + 1;
			} else if (Character.isLetter(c) || c == '_') {
				int j = i + 1;
				while (j < n && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '_' || s.charAt(j) == '$')) {
					j++;
				}
				out.add(new Token(Type.WORD, s.substring(i, j)));
				i = j;
			} else if (Character.isDigit(c)) {
				int j = i + 1;
				while (j < n && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '.')) {
					j++;
				}
				out.add(new Token(Type.NUMBER, s.substring(i, j)));
				i = j;
			} else {
				out.add(new Token(Type.PUNCT, String.valueOf(c)));
				i++;
			}
		}
		return out;
	}

	/** Index of the closing quote (a doubled quote is an escape), or -1. */
	private static int closing(String s, int open, char q) {
		int i = open + 1;
		while (i < s.length()) {
			if (s.charAt(i) == q) {
				if (i + 1 < s.length() && s.charAt(i + 1) == q) {
					i += 2;
					continue;
				}
				return i;
			}
			i++;
		}
		return -1;
	}
}
