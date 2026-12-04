package pl.course.copilot.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.RuleId;
import pl.course.copilot.llm.guard.NumberMismatch;

/** ADR-002 section 3.5: a chat mismatch appends a separate final line "Uwaga: wartość {x} różni się od wyniku reguły {Rn} ({y})." */
class NumberNotesTest {

	@Test
	void noMismatchLeavesTheTextUnchanged() {
		assertThat(NumberNotes.appendTo("Odpowiedź.", List.of())).isEqualTo("Odpowiedź.");
	}

	@Test
	void eachMismatchIsASeparateFinalLine() {
		String out = NumberNotes.appendTo("Zwrot po 30 dniach.\n", List.of(
				new NumberMismatch(NumberMismatch.Kind.DAYS, "30 dni", RuleId.R3, "20"),
				new NumberMismatch(NumberMismatch.Kind.MONTHS, "12 miesięcy", RuleId.R5, "24")));
		assertThat(out).isEqualTo("""
				Zwrot po 30 dniach.

				Uwaga: wartość 30 dni różni się od wyniku reguły R3 (20).

				Uwaga: wartość 12 miesięcy różni się od wyniku reguły R5 (24).""");
		assertThat(out.lines().reduce((a, b) -> b)).contains("Uwaga: wartość 12 miesięcy różni się od wyniku reguły R5 (24).");
	}
}
