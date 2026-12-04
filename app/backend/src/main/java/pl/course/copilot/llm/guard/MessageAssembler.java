package pl.course.copilot.llm.guard;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import pl.course.copilot.common.RuleResult;

/** Builds the first agent message in the fixed order of ADR-002 section 3.4 (D-002-2). */
public class MessageAssembler {

	static final String GREETING = "Dzień dobry,";
	static final String NO_DECISION = "Brak propozycji — decyzję podejmuje konsultant";
	static final String INJECTION_NOTE = "Opis zawiera polecenia skierowane do systemu, które zostały zignorowane.";
	static final String CLOSING = "To jest propozycja systemu. Ostateczną decyzję podejmuje konsultant.";

	public String assemble(AssemblyInput input) {
		Objects.requireNonNull(input.nextStep(), "nextStep");
		List<String> blocks = new ArrayList<>();

		blocks.add(GREETING);

		blocks.add("### Proponowana decyzja\n\n"
				+ (input.decision() == null ? NO_DECISION : input.decision().labelPl()));

		List<String> justification = new ArrayList<>();
		justification.add("### Uzasadnienie");
		justification.add(basisLine(input.basisRules()));
		if (notBlank(input.justificationPl())) {
			justification.add(input.justificationPl());
		}
		if (notBlank(input.r6QuoteOrNull())) {
			justification.add("> Karta produktu: " + input.r6QuoteOrNull());
		}
		blocks.add(String.join("\n\n", justification));

		if (input.conflictOrNull() != null) {
			blocks.add("### Konflikt\n\n"
					+ "- Ocena agenta: " + input.conflictOrNull().aiSidePl() + "\n"
					+ "- Wynik reguł / modelu decyzyjnego: " + input.conflictOrNull().otherSidePl());
		}

		if (input.injectionDetected()) {
			blocks.add("### Uwaga\n\n" + INJECTION_NOTE);
		}

		List<String> nextStep = new ArrayList<>();
		nextStep.add("### Następny krok");
		nextStep.add(input.nextStep().labelPl());
		if (notBlank(input.nextStepInstructionsPl())) {
			nextStep.add(input.nextStepInstructionsPl());
		}
		if (input.customerQuestionsPl() != null && !input.customerQuestionsPl().isEmpty()) {
			nextStep.add(numbered(input.customerQuestionsPl()));
		}
		blocks.add(String.join("\n\n", nextStep));

		blocks.add(CLOSING);
		return String.join("\n\n", blocks);
	}

	private static String basisLine(List<RuleResult> basisRules) {
		if (basisRules == null || basisRules.isEmpty()) {
			return "Podstawa: brak";
		}
		return "Podstawa: " + basisRules.stream()
				.map(r -> r.id().name() + " " + r.namePl() + " — " + r.result().labelPl())
				.collect(Collectors.joining("; "));
	}

	private static String numbered(List<String> items) {
		List<String> lines = new ArrayList<>();
		for (int i = 0; i < items.size(); i++) {
			lines.add((i + 1) + ". " + items.get(i));
		}
		return String.join("\n", lines);
	}

	private static boolean notBlank(String s) {
		return s != null && !s.isBlank();
	}
}
