package pl.course.copilot.chat;

import java.util.List;

import pl.course.copilot.llm.guard.NumberMismatch;

/**
 * The system note of a chat reply whose numbers differ from the rule values (ADR-002 section 3.5): each mismatch is
 * appended as a separate final line "Uwaga: wartość {x} różni się od wyniku reguły {Rn} ({y})."
 */
final class NumberNotes {

	private NumberNotes() {
	}

	/** The text that follows the reply: one paragraph per mismatch, empty when there is none. */
	static String suffix(String text, List<NumberMismatch> mismatches) {
		StringBuilder sb = new StringBuilder();
		boolean first = true;
		for (NumberMismatch m : mismatches) {
			if (first) {
				sb.append(text.endsWith("\n\n") || text.isEmpty() ? "" : text.endsWith("\n") ? "\n" : "\n\n");
				first = false;
			}
			else {
				sb.append("\n\n");
			}
			sb.append(m.toNotePl());
		}
		return sb.toString();
	}

	static String appendTo(String text, List<NumberMismatch> mismatches) {
		return text + suffix(text, mismatches);
	}
}
