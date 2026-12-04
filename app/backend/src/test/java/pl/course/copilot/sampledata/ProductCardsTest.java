package pl.course.copilot.sampledata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import pl.course.copilot.llm.TestAppProperties;

/** ADR-002 section 3.7: the 12 product cards held in memory and the case-insensitive token scoring. */
class ProductCardsTest {

	@TempDir
	Path tmp;

	private static Path kbDir() {
		return Path.of(TestAppProperties.load().sampleData().dir()).resolve("kb");
	}

	private static ProductCards cards() {
		return new ProductCards(kbDir());
	}

	@Test
	void loadsAllTwelveCardsFromTheRealKbFolder() {
		List<ProductCard> all = cards().all();
		assertThat(all).hasSize(12);
		assertThat(all).allSatisfy(c -> {
			assertThat(c.fileName()).endsWith(".md");
			assertThat(c.title()).isNotBlank();
			assertThat(c.sections()).hasSizeGreaterThanOrEqualTo(2);
		});
	}

	@Test
	void aKnownIssuePhraseReturnsThatCardFirst() {
		List<ProductCards.Hit> hits = cards().search("migotanie ekranu OLED przy 90 Hz po aktualizacji sterownika");
		assertThat(hits).isNotEmpty().hasSizeLessThanOrEqualTo(3);
		assertThat(hits.get(0).fileName()).isEqualTo("aurix-probook-14.md");
		assertThat(hits.get(0).heading()).contains("Znane problemy");
		assertThat(hits.get(0).text()).contains("migotanie");
	}

	@Test
	void searchIgnoresCaseAndPolishDiacritics() {
		List<ProductCards.Hit> hits = cards().search("PRZYSPIESZONA DEGRADACJA OGNIWA BATERII");
		assertThat(hits.get(0).fileName()).isEqualTo("nexon-x15.md");
		assertThat(cards().search("gwarancja miesiące").get(0).text()).containsIgnoringCase("miesiace");
	}

	@Test
	void aBlankQueryOrNoMatchGivesNoHits() {
		assertThat(cards().search("   ")).isEmpty();
		assertThat(cards().search("zzzzqqqq")).isEmpty();
	}

	@Test
	void aMissingKbFolderFailsStartup() {
		assertThatThrownBy(() -> new ProductCards(tmp.resolve("no-such-kb")))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("no-such-kb");
	}
}
