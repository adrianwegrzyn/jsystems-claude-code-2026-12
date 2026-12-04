package pl.course.copilot.llm.prompt;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.CaseType;

/** Checklist of ADR-003 section 3.6: one robust Polish key phrase per required bullet. */
class PolicyContentTest {

	private final PromptLibrary library = new PromptLibrary();

	private static final List<String> RETURNS = List.of(
			"14 dni", // window of 14 days
			"daty zamówienia", // counted from the order date
			"nie nosi śladów użytkowania", // condition 1
			"jest kompletne", // condition 2
			"oryginalnym opakowaniu", // condition 3
			"Dostarczono niewłaściwy produkt", // seller-fault exception
			"nie obowiązuje okno 14 dni", // no window in the exception
			"24 miesiące", // warranty limit still applies
			"zawsze trafia do weryfikacji", // exception always goes to verification
			"częściowego zwrotu", // partial refund
			"Kwotę zwrotu ustala konsultant", // amount set by a human
			"Nexon Tab S8", // product note
			"Rysik", // stylus
			"nie oznacza, że zestaw jest niekompletny", // stylus is not an incomplete set
			"B2B", // B2B not applied
			"nie są stosowane");

	private static final List<String> COMPLAINTS = List.of(
			"24 miesiące", // warranty
			"Uszkodzenia mechaniczne spowodowane przez użytkownika", // exclusion
			"kwalifikujący się", // qualifying known issues
			"niekwalifikujący się", // non-qualifying known issues
			"katalogu znanych problemów", // catalogue
			"odrębnie dla każdego produktu", // by product
			"diagnozy serwisowej", // no known issue, no damage
			"Uszkodzenie w transporcie", // transport damage
			"leży po stronie sklepu", // seller fault
			"Wybór naprawy lub wymiany nie należy do systemu", // not chosen by the system
			"Historia klienta", // history
			"wyłącznie kontekstem");

	@Test
	void returnsPolicyContainsEveryRequiredBullet() {
		assertThat(library.policy(CaseType.RETURN)).contains(RETURNS);
	}

	@Test
	void complaintsPolicyContainsEveryRequiredBullet() {
		assertThat(library.policy(CaseType.COMPLAINT)).contains(COMPLAINTS);
	}

	@Test
	void policiesDoNotCiteHistoricalDecisionsOrInventNumbers() {
		Pattern number = Pattern.compile("(?<![\\p{L}\\p{N}])\\d+(?![\\p{L}\\p{N}])");
		for (CaseType type : CaseType.values()) {
			String p = library.policy(type);
			assertThat(p).as(type.name()).doesNotContain("{{").doesNotContainIgnoringCase("tabela complaints")
					.doesNotContainIgnoringCase("complaints.csv");
			Matcher m = number.matcher(p);
			while (m.find()) {
				assertThat(m.group()).as("number in " + type).isIn("14", "24");
			}
		}
	}
}
