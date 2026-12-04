package pl.course.copilot.llm.guard;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.Decision;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.common.RuleResult;

class MessageAssemblerTest {

	private static final String CLOSING = "To jest propozycja systemu. Ostateczną decyzję podejmuje konsultant.";

	private final MessageAssembler assembler = new MessageAssembler();

	private static RuleResult r4Unmet() {
		LinkedHashMap<String, String> in = new LinkedHashMap<>();
		in.put("dni od zakupu", "15");
		in.put("limit", "14");
		return new RuleResult(RuleId.R4, RuleId.R4.labelPl(), RuleOutcome.NIESPELNIONA, in, "x");
	}

	private static RuleResult r1Met() {
		return new RuleResult(RuleId.R1, RuleId.R1.labelPl(), RuleOutcome.SPELNIONA, new LinkedHashMap<>(), "x");
	}

	private static AssemblyInput returnDay15(boolean injection, Conflict conflict, List<String> questions) {
		return new AssemblyInput(
				Decision.REJECTED,
				NextStep.READY,
				List.of(r4Unmet(), r1Met()),
				"Zwrot zgłoszono po upływie okna zwrotu.",
				null,
				conflict,
				injection,
				"Poinformuj klienta o odrzuceniu zwrotu.",
				questions);
	}

	@Test
	void dayFifteenReturnMessageHasExactShapeAndOrder() {
		String msg = assembler.assemble(returnDay15(false, null, List.of()));

		String expected = String.join("\n\n",
				"Dzień dobry,",
				"### Proponowana decyzja",
				"Odrzucona",
				"### Uzasadnienie",
				"Podstawa: R4 Okno zwrotu (14 dni) — niespełniona; R1 Zamówienie istnieje — spełniona",
				"Zwrot zgłoszono po upływie okna zwrotu.",
				"### Następny krok",
				"Propozycja gotowa",
				"Poinformuj klienta o odrzuceniu zwrotu.",
				CLOSING);
		assertThat(msg).isEqualTo(expected);
	}

	@Test
	void closingLineIsTheLastLineVerbatim() {
		String msg = assembler.assemble(returnDay15(true, new Conflict("Zwrot", "Odrzucenie"), List.of("Pytanie?")));

		assertThat(msg).endsWith("\n\n" + CLOSING);
		assertThat(msg.lines().reduce((a, b) -> b)).contains(CLOSING);
	}

	@Test
	void sectionOrderIsFixedWhenAllOptionalSectionsArePresent() {
		String msg = assembler.assemble(returnDay15(true, new Conflict("A", "B"), List.of("Q1", "Q2")));

		List<String> headings = List.of("Dzień dobry,", "### Proponowana decyzja", "### Uzasadnienie",
				"### Konflikt", "### Uwaga", "### Następny krok", CLOSING);
		int last = -1;
		for (String h : headings) {
			int at = msg.indexOf(h);
			assertThat(at).as(h).isGreaterThan(last);
			last = at;
		}
	}

	@Test
	void conflictSectionNamesBothSidesOnlyWhenConflictExists() {
		String withConflict = assembler.assemble(returnDay15(false,
				new Conflict("Agent widzi uszkodzenie", "Reguły: brak uszkodzenia"), List.of()));
		assertThat(withConflict).contains("### Konflikt\n\n- Ocena agenta: Agent widzi uszkodzenie\n"
				+ "- Wynik reguł / modelu decyzyjnego: Reguły: brak uszkodzenia");

		String without = assembler.assemble(returnDay15(false, null, List.of()));
		assertThat(without).doesNotContain("### Konflikt");
	}

	@Test
	void uwagaSectionOnlyWhenInjectionDetectedWithExactText() {
		String flagged = assembler.assemble(returnDay15(true, null, List.of()));
		assertThat(flagged).contains("### Uwaga\n\nOpis zawiera polecenia skierowane do systemu, "
				+ "które zostały zignorowane.");

		String clean = assembler.assemble(returnDay15(false, null, List.of()));
		assertThat(clean).doesNotContain("### Uwaga");
	}

	@Test
	void customerQuestionsAreNumberedInOrder() {
		String msg = assembler.assemble(new AssemblyInput(Decision.ACCEPTED, NextStep.ASK_CUSTOMER, List.of(),
				null, null, null, false, "Zapytaj klienta.", List.of("Czy zdjęcie jest wyraźne?", "Kiedy kupiono?")));

		assertThat(msg).contains("### Następny krok\n\nDopytaj klienta\n\nZapytaj klienta.\n\n"
				+ "1. Czy zdjęcie jest wyraźne?\n2. Kiedy kupiono?");
	}

	@Test
	void nullDecisionUsesBriefPolishText() {
		String msg = assembler.assemble(new AssemblyInput(null, NextStep.NEEDS_REVIEW, List.of(), null, null,
				null, false, "Sprawdź zdjęcie.", List.of()));

		assertThat(msg).contains("### Proponowana decyzja\n\nBrak propozycji — decyzję podejmuje konsultant");
		assertThat(msg).contains("### Następny krok\n\nWymaga weryfikacji\n\nSprawdź zdjęcie.");
	}

	@Test
	void r6QuoteIsRenderedAsBlockquoteWhenPresent() {
		String msg = assembler.assemble(new AssemblyInput(Decision.ACCEPTED, NextStep.READY, List.of(),
				"Uzasadnienie.", "Ekspres może nie grzać wody po aktualizacji.", null, false, "Potwierdź.", List.of()));

		assertThat(msg).contains("Uzasadnienie.\n\n> Karta produktu: Ekspres może nie grzać wody po aktualizacji.\n\n");
	}

	@Test
	void customerQuestionsNullIsTreatedAsEmpty() {
		String msg = assembler.assemble(new AssemblyInput(Decision.ACCEPTED, NextStep.READY, List.of(), "x",
				null, null, false, "y", null));

		assertThat(msg).doesNotContain("1. ");
		assertThat(msg).endsWith(CLOSING);
	}
}
