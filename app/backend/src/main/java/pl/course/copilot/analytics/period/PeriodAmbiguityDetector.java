package pl.course.copilot.analytics.period;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.Month;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * ADR-006 3.1 ambiguity rules. A message is ambiguous when it has a vague period term, or a current or previous
 * year term in the December to January window, and no explicit period. The term lists come from
 * {@code knowledge/analytics-period-terms.txt}.
 */
public final class PeriodAmbiguityDetector {

	static final String TERMS_RESOURCE = "/knowledge/analytics-period-terms.txt";

	private static final List<String> QUICK_REPLIES = List.of("ostatnie 30 dni", "ostatni kwartał", "ostatnie 12 miesięcy");

	/** Explicit periods, matched on folded text (lower case, no diacritics). */
	private static final List<Pattern> EXPLICIT_PATTERNS = List.of(
			Pattern.compile("\\b\\d{4}-\\d{2}-\\d{2}\\b"),
			Pattern.compile("\\b\\d{4}\\b"),
			Pattern.compile("\\bostatni(e|ch)\\s+\\d+\\s+(dni|dnia|tygod\\w*|miesi\\w*)\\b"),
			Pattern.compile("\\b[1-4]\\s+kwartal\\w*"),
			Pattern.compile("\\bkwartal\\w*\\s+[1-4]\\b"),
			Pattern.compile("\\b(ostatni|poprzedni)\\w*\\s+kwartal\\w*"));

	/** Roman numerals are matched on the raw text, in upper case only, so the conjunction "i" does not count. */
	private static final Pattern ROMAN_QUARTER = Pattern.compile(
			"\\b(?:I|II|III|IV)\\s+[Kk]warta|[Kk]warta\\w*\\s+(?:I|II|III|IV)\\b");

	private final List<Pattern> vagueTerms;
	private final List<Pattern> yearTerms;
	private final List<Pattern> monthTerms;

	public PeriodAmbiguityDetector() {
		Map<String, List<String>> sections = loadSections();
		this.vagueTerms = compile(sections.get("vague"));
		this.yearTerms = compile(concat(sections.get("current-year"), sections.get("previous-year")));
		this.monthTerms = compile(sections.get("month"));
	}

	public boolean isAmbiguous(String message, LocalDate businessDate) {
		Objects.requireNonNull(message, "message");
		Objects.requireNonNull(businessDate, "businessDate");
		String folded = fold(message);
		if (hasExplicitPeriod(message, folded)) {
			return false;
		}
		if (anyMatch(vagueTerms, folded)) {
			return true;
		}
		return inYearWindow(businessDate) && anyMatch(yearTerms, folded);
	}

	public List<String> quickReplies() {
		return QUICK_REPLIES;
	}

	private boolean hasExplicitPeriod(String raw, String folded) {
		return EXPLICIT_PATTERNS.stream().anyMatch(p -> p.matcher(folded).find())
				|| ROMAN_QUARTER.matcher(raw).find()
				|| anyMatch(monthTerms, folded);
	}

	private static boolean inYearWindow(LocalDate date) {
		return date.getMonth() == Month.DECEMBER || date.getMonth() == Month.JANUARY;
	}

	private static boolean anyMatch(List<Pattern> terms, String folded) {
		return terms.stream().anyMatch(t -> t.matcher(folded).find());
	}

	private static List<Pattern> compile(List<String> entries) {
		List<Pattern> patterns = new ArrayList<>();
		for (String entry : entries) {
			patterns.add(Pattern.compile("\\b" + Pattern.quote(fold(entry)) + "\\b"));
		}
		return List.copyOf(patterns);
	}

	private static List<String> concat(List<String> a, List<String> b) {
		List<String> all = new ArrayList<>(a);
		all.addAll(b);
		return all;
	}

	/** Lower case, the Polish ł replaced, diacritics removed. */
	static String fold(String text) {
		String lower = text.toLowerCase(Locale.ROOT).replace('ł', 'l');
		return Normalizer.normalize(lower, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
	}

	private static Map<String, List<String>> loadSections() {
		Map<String, List<String>> sections = new HashMap<>();
		for (String name : List.of("vague", "current-year", "previous-year", "month")) {
			sections.put(name, new ArrayList<>());
		}
		String current = null;
		try (InputStream in = PeriodAmbiguityDetector.class.getResourceAsStream(TERMS_RESOURCE)) {
			if (in == null) {
				throw new IllegalStateException("Missing classpath resource " + TERMS_RESOURCE);
			}
			BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
			for (String line = reader.readLine(); line != null; line = reader.readLine()) {
				String trimmed = line.trim();
				if (trimmed.isEmpty() || trimmed.startsWith("#")) {
					continue;
				}
				if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
					current = trimmed.substring(1, trimmed.length() - 1);
					if (!sections.containsKey(current)) {
						throw new IllegalStateException("Unknown section in " + TERMS_RESOURCE + ": " + current);
					}
				} else if (current == null) {
					throw new IllegalStateException("Entry before any section in " + TERMS_RESOURCE + ": " + trimmed);
				} else {
					sections.get(current).add(trimmed);
				}
			}
		} catch (IOException e) {
			throw new IllegalStateException("Cannot read " + TERMS_RESOURCE, e);
		}
		return sections;
	}
}
