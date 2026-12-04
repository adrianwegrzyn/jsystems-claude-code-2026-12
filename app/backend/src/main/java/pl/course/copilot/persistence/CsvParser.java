package pl.course.copilot.persistence;

import java.util.ArrayList;
import java.util.List;

/** Minimal RFC 4180 parser: quoted fields, doubled quotes, embedded commas and newlines, CRLF. */
public final class CsvParser {

	private CsvParser() {
	}

	/** Returns every record (the header included) as a list of fields; blank lines are skipped. */
	public static List<List<String>> parse(String text) {
		List<List<String>> records = new ArrayList<>();
		List<String> record = new ArrayList<>();
		StringBuilder field = new StringBuilder();
		boolean inQuotes = false;
		boolean fieldQuoted = false;
		int n = text.length();
		for (int i = 0; i < n; i++) {
			char c = text.charAt(i);
			if (inQuotes) {
				if (c == '"') {
					if (i + 1 < n && text.charAt(i + 1) == '"') {
						field.append('"');
						i++;
					} else {
						inQuotes = false;
					}
				} else {
					field.append(c);
				}
			} else if (c == '"') {
				inQuotes = true;
				fieldQuoted = true;
			} else if (c == ',') {
				record.add(field.toString());
				field.setLength(0);
				fieldQuoted = false;
			} else if (c == '\r' || c == '\n') {
				if (c == '\r' && i + 1 < n && text.charAt(i + 1) == '\n') {
					i++;
				}
				endRecord(records, record, field, fieldQuoted);
				record = new ArrayList<>();
				fieldQuoted = false;
			} else {
				field.append(c);
			}
		}
		if (inQuotes) {
			throw new IllegalArgumentException("Unterminated quoted CSV field");
		}
		endRecord(records, record, field, fieldQuoted);
		return records;
	}

	private static void endRecord(List<List<String>> records, List<String> record, StringBuilder field, boolean quoted) {
		if (record.isEmpty() && field.isEmpty() && !quoted) {
			return; // blank line
		}
		record.add(field.toString());
		field.setLength(0);
		records.add(record);
	}
}
