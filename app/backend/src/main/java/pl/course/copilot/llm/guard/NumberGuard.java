package pl.course.copilot.llm.guard;

import java.math.BigInteger;
import java.text.Normalizer;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleResult;

/** Pure check of model text against rule values and the business date (ADR-002 section 3.5, AC-18). */
public class NumberGuard {

	private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
	private static final Pattern DAYS = Pattern.compile(
			"(?<!\\d)(\\d+)[\\s\\u00A0]+(dzień|dnia|dni)(?!\\p{L})", FLAGS);
	private static final Pattern MONTHS = Pattern.compile(
			"(?<!\\d)(\\d+)[\\s\\u00A0]+(miesiąc|miesiąca|miesiące|miesięcy)(?!\\p{L})", FLAGS);
	private static final Pattern ISO_DATE = Pattern.compile("(?<!\\d)(\\d{4})-(\\d{2})-(\\d{2})(?!\\d)");
	private static final Pattern PL_DATE = Pattern.compile("(?<!\\d)(\\d{2})\\.(\\d{2})\\.(\\d{4})(?!\\d)");
	private static final Pattern INTEGER = Pattern.compile("\\d+");

	private static final String DAYS_KEY = "dni od zakupu";
	private static final String PURCHASE_KEY = "data zakupu";
	private static final String WARRANTY_MONTHS_EXPECTED = "24";
	/**
	 * Policy constants the model quotes rather than computes (ADR-002 section 3.5): the 14-day return window and the
	 * 24-month warranty. They are allowed even when no rule input carries them (R4 is "nie dotyczy" for complaints and
	 * wrong-item returns; R5 lists dates, not the month count).
	 */
	private static final String RETURN_WINDOW_DAYS = "14";

	public List<NumberMismatch> check(String text, List<RuleResult> rules, LocalDate businessDate) {
		String source = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFC);
		List<RuleResult> ruleList = rules == null ? List.of() : rules;

		Set<String> allowedIntegers = new HashSet<>();
		Set<LocalDate> allowedDates = new HashSet<>();
		if (businessDate != null) {
			allowedDates.add(businessDate);
		}
		for (RuleResult rule : ruleList) {
			for (String value : rule.inputs().values()) {
				collectDates(value, allowedDates);
				if (!isDateValue(value)) {
					collectIntegers(value, allowedIntegers);
				}
			}
		}

		List<Hit> hits = new ArrayList<>();

		Matcher days = DAYS.matcher(source);
		while (days.find()) {
			String n = normalizeInteger(days.group(1));
			if (!allowedIntegers.contains(n) && !RETURN_WINDOW_DAYS.equals(n)) {
				hits.add(new Hit(days.start(), new NumberMismatch(NumberMismatch.Kind.DAYS, days.group(),
						RuleId.R3, valueOf(ruleList, RuleId.R3, DAYS_KEY))));
			}
		}

		Matcher months = MONTHS.matcher(source);
		while (months.find()) {
			String n = normalizeInteger(months.group(1));
			if (!allowedIntegers.contains(n) && !WARRANTY_MONTHS_EXPECTED.equals(n)) {
				hits.add(new Hit(months.start(), new NumberMismatch(NumberMismatch.Kind.MONTHS, months.group(),
						RuleId.R5, WARRANTY_MONTHS_EXPECTED)));
			}
		}

		for (Pattern datePattern : List.of(ISO_DATE, PL_DATE)) {
			Matcher dates = datePattern.matcher(source);
			while (dates.find()) {
				LocalDate parsed = parseDate(dates.group());
				if (parsed == null || !allowedDates.contains(parsed)) {
					hits.add(new Hit(dates.start(), new NumberMismatch(NumberMismatch.Kind.DATE, dates.group(),
							RuleId.R3, valueOf(ruleList, RuleId.R3, PURCHASE_KEY))));
				}
			}
		}

		hits.sort(Comparator.comparingInt(Hit::start));
		List<NumberMismatch> result = new ArrayList<>(hits.size());
		for (Hit hit : hits) {
			result.add(hit.mismatch());
		}
		return result;
	}

	private record Hit(int start, NumberMismatch mismatch) {
	}

	private static boolean isDateValue(String value) {
		return ISO_DATE.matcher(value).find() || PL_DATE.matcher(value).find();
	}

	private static void collectDates(String value, Set<LocalDate> into) {
		for (Pattern datePattern : List.of(ISO_DATE, PL_DATE)) {
			Matcher m = datePattern.matcher(value);
			while (m.find()) {
				LocalDate parsed = parseDate(m.group());
				if (parsed != null) {
					into.add(parsed);
				}
			}
		}
	}

	private static void collectIntegers(String value, Set<String> into) {
		Matcher m = INTEGER.matcher(value);
		while (m.find()) {
			into.add(normalizeInteger(m.group()));
		}
	}

	private static String normalizeInteger(String digits) {
		return new BigInteger(digits).toString();
	}

	private static LocalDate parseDate(String text) {
		try {
			if (text.indexOf('-') >= 0) {
				return LocalDate.parse(text);
			}
			return LocalDate.of(
					Integer.parseInt(text.substring(6, 10)),
					Integer.parseInt(text.substring(3, 5)),
					Integer.parseInt(text.substring(0, 2)));
		} catch (DateTimeException | NumberFormatException e) {
			return null;
		}
	}

	private static String valueOf(List<RuleResult> rules, RuleId id, String key) {
		for (RuleResult rule : rules) {
			if (rule.id() == id) {
				Map<String, String> inputs = rule.inputs();
				String value = inputs.get(key);
				return value == null ? "brak" : value;
			}
		}
		return "brak";
	}
}
