package pl.course.copilot.sampledata;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import pl.course.copilot.config.AppProperties;

/**
 * The product cards held in memory (ADR-002 section 3.7, ADR-000 module table). They are read once at startup from
 * {@code <app.sample-data.dir>/kb}; a missing folder fails startup. {@link #search} is a case-insensitive token
 * scoring over the card sections that ignores Polish diacritics and the last letters of long words.
 */
@Component
public class ProductCards {

	static final int MAX_HITS = 3;

	private final List<ProductCard> cards;

	@Autowired
	public ProductCards(AppProperties props) {
		this(Path.of(props.sampleData().dir()).resolve("kb"));
	}

	public ProductCards(Path kbDir) {
		if (!Files.isDirectory(kbDir)) {
			throw new IllegalStateException("Product card folder not found: " + kbDir.toAbsolutePath()
					+ " (check APP_SAMPLE_DATA_DIR)");
		}
		List<Path> files;
		try (Stream<Path> s = Files.list(kbDir)) {
			files = s.filter(p -> p.getFileName().toString().endsWith(".md")).sorted().toList();
		}
		catch (IOException e) {
			throw new UncheckedIOException("Cannot list " + kbDir, e);
		}
		List<ProductCard> loaded = new ArrayList<>();
		for (Path file : files) {
			try {
				loaded.add(parse(file.getFileName().toString(), Files.readString(file, StandardCharsets.UTF_8)));
			}
			catch (IOException e) {
				throw new UncheckedIOException("Cannot read card " + file, e);
			}
		}
		this.cards = List.copyOf(loaded);
	}

	public List<ProductCard> all() {
		return cards;
	}

	/** One scored section: {@code score} is only meaningful for ordering. */
	public record Hit(String fileName, String heading, String text, int score) {
	}

	/** The top {@value #MAX_HITS} sections with a positive score, best first; empty for a blank query. */
	public List<Hit> search(String query) {
		List<String> tokens = tokens(query);
		if (tokens.isEmpty()) {
			return List.of();
		}
		List<Hit> hits = new ArrayList<>();
		for (ProductCard card : cards) {
			for (ProductCard.Section section : card.sections()) {
				String heading = normalize(section.heading());
				String body = normalize(section.text());
				int score = 0;
				for (String token : tokens) {
					String stem = stem(token);
					score += 3 * occurrences(heading, stem) + occurrences(body, stem);
				}
				if (score > 0) {
					hits.add(new Hit(card.fileName(), section.heading(), section.text(), score));
				}
			}
		}
		hits.sort(Comparator.comparingInt(Hit::score).reversed().thenComparing(Hit::fileName)
				.thenComparing(Hit::heading));
		return hits.size() > MAX_HITS ? List.copyOf(hits.subList(0, MAX_HITS)) : List.copyOf(hits);
	}

	// ---- parsing and scoring ----

	private static ProductCard parse(String fileName, String content) {
		List<ProductCard.Section> sections = new ArrayList<>();
		String title = fileName;
		String heading = null;
		StringBuilder body = new StringBuilder();
		for (String line : content.split("\\R", -1)) {
			if (line.startsWith("## ")) {
				flush(sections, heading, body);
				heading = line.substring(3).strip();
				body.setLength(0);
			}
			else if (line.startsWith("# ") && heading == null) {
				title = line.substring(2).strip();
				heading = title;
			}
			else {
				body.append(line).append('\n');
			}
		}
		flush(sections, heading, body);
		return new ProductCard(fileName, title, List.copyOf(sections));
	}

	private static void flush(List<ProductCard.Section> sections, String heading, StringBuilder body) {
		String text = body.toString().strip();
		if (heading != null && !text.isEmpty()) {
			sections.add(new ProductCard.Section(heading, text));
		}
	}

	private static List<String> tokens(String query) {
		List<String> tokens = new ArrayList<>();
		if (query == null) {
			return tokens;
		}
		for (String t : normalize(query).split("[^a-z0-9]+")) {
			boolean useful = t.length() >= 3 || (!t.isEmpty() && t.chars().allMatch(Character::isDigit));
			if (useful && !tokens.contains(t)) {
				tokens.add(t);
			}
		}
		return tokens;
	}

	/** Lower case, without diacritics (the cards are written without them, the questions are not). */
	static String normalize(String text) {
		String lower = text.toLowerCase(Locale.ROOT).replace('ł', 'l');
		return Normalizer.normalize(lower, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
	}

	/** Long words lose their last two letters so that "baterii" and "bateria" meet. */
	private static String stem(String token) {
		return token.length() > 5 ? token.substring(0, token.length() - 2) : token;
	}

	private static int occurrences(String text, String needle) {
		int count = 0;
		for (int i = text.indexOf(needle); i >= 0; i = text.indexOf(needle, i + needle.length())) {
			count++;
		}
		return count;
	}
}
