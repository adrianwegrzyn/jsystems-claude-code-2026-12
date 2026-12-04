package pl.course.copilot.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;

import pl.course.copilot.llm.TestAppProperties;

/** TAC-003-05: the catalogue against the real cards from the configured sample-data folder. */
class KnownIssueCatalogueIntegrityTest {

	@TempDir
	Path tmp;

	private static Path kbDir() {
		return Path.of(TestAppProperties.load().sampleData().dir()).resolve("kb");
	}

	private static String yaml() throws IOException {
		try (var in = new ClassPathResource(KnownIssueCatalogue.RESOURCE).getInputStream()) {
			// LF regardless of the checkout (core.autocrlf or git archive give CRLF on Windows)
			return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
		}
	}

	@Test
	void realCatalogueMatchesTheTwelveCards() throws IOException {
		Path kb = kbDir();
		long cards;
		try (Stream<Path> s = Files.list(kb)) {
			cards = s.filter(p -> p.toString().endsWith(".md")).count();
		}
		assertThat(cards).isEqualTo(12);
		var catalogue = new KnownIssueCatalogue(yaml(), kb);
		assertThat(catalogue.entries()).hasSize(12);
		for (KnownIssueEntry e : catalogue.entries()) {
			String card = Files.readString(kb.resolve(e.cardFile()), StandardCharsets.UTF_8);
			assertThat(card).as(e.cardFile()).contains(e.quote()).contains("**ID w bazie:** " + e.productId());
		}
	}

	private Path copyCards() throws IOException {
		Path copy = tmp.resolve("kb");
		Files.createDirectories(copy);
		try (Stream<Path> s = Files.list(kbDir())) {
			for (Path p : s.toList()) {
				Files.copy(p, copy.resolve(p.getFileName()), StandardCopyOption.REPLACE_EXISTING);
			}
		}
		return copy;
	}

	@Test
	void editedCardFailsStartupNamingTheCard() throws IOException {
		Path copy = copyCards();
		Path card = copy.resolve("nexon-x15.md");
		Files.writeString(card, Files.readString(card, StandardCharsets.UTF_8).replace("kwalifikuja sie", "kwalifikuja się"),
				StandardCharsets.UTF_8);
		String yaml = yaml();
		assertThatThrownBy(() -> new KnownIssueCatalogue(yaml, copy))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("nexon-x15.md");
	}

	@Test
	void cardWithoutRecordFails() throws IOException {
		Path copy = copyCards();
		Files.writeString(copy.resolve("new-card.md"), "# x\n- **ID w bazie:** 13\n", StandardCharsets.UTF_8);
		String yaml = yaml();
		assertThatThrownBy(() -> new KnownIssueCatalogue(yaml, copy))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("new-card.md");
	}

	@Test
	void recordWithoutCardFails() throws IOException {
		Path copy = copyCards();
		Files.delete(copy.resolve("velar-watch-2.md"));
		String yaml = yaml();
		assertThatThrownBy(() -> new KnownIssueCatalogue(yaml, copy))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("velar-watch-2.md");
	}

	@Test
	void wrongProductIdFails() throws IOException {
		String broken = yaml().replace("productId: 4\n", "productId: 44\n");
		Path kb = kbDir();
		assertThatThrownBy(() -> new KnownIssueCatalogue(broken, kb))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("velar-slim-17.md");
	}

	@Test
	void lookupReportsNoCard() throws IOException {
		var catalogue = new KnownIssueCatalogue(yaml(), kbDir());
		assertThat(catalogue.lookup(13, LocalDate.parse("2026-01-01")).status())
				.isEqualTo(KnownIssueLookup.Status.NO_CARD);
	}
}
