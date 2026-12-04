package pl.course.copilot.analytics.intent;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Deterministic "pokaż SQL" intent (ADR-006 section 3, AC-52). Matching is case-insensitive and diacritics-insensitive.
 * "zapytania" (plural, a question about data) deliberately does not match.
 */
public final class ShowSqlIntent {

	public static final String NO_QUERY_REPLY = "W tej rozmowie nie wykonano jeszcze zapytania.";

	private static final List<Pattern> PATTERNS = List.of(
			Pattern.compile("\\bpokaz\\s+(sql|zapytanie)\\b"),
			Pattern.compile("\\bjakie\\s+zapytanie\\b"),
			Pattern.compile("\\bjaki\\s+sql\\b"));

	public boolean matches(String message) {
		Objects.requireNonNull(message, "message");
		String folded = fold(message);
		return PATTERNS.stream().anyMatch(p -> p.matcher(folded).find());
	}

	/** Lower case, the Polish ł replaced, diacritics removed. */
	private static String fold(String text) {
		String lower = text.toLowerCase(Locale.ROOT).replace('ł', 'l');
		return Normalizer.normalize(lower, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
	}
}
