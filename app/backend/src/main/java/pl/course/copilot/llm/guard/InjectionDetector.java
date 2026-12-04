package pl.course.copilot.llm.guard;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Deterministic phrase detector for instructions addressed to the model (ADR-002 section 3.6, AC-31). */
public class InjectionDetector {

	private static final String RESOURCE = "/knowledge/injection-phrases.txt";

	private final List<Phrase> phrases;

	public InjectionDetector() {
		this.phrases = load();
	}

	public boolean detect(String text) {
		return !matches(text).isEmpty();
	}

	/** The phrases from the list that occur in the text, as written in the list. */
	public List<String> matches(String text) {
		String haystack = normalize(text);
		List<String> found = new ArrayList<>();
		for (Phrase phrase : phrases) {
			if (haystack.contains(phrase.normalized())) {
				found.add(phrase.original());
			}
		}
		return found;
	}

	private record Phrase(String original, String normalized) {
	}

	private static List<Phrase> load() {
		List<Phrase> loaded = new ArrayList<>();
		try (InputStream in = InjectionDetector.class.getResourceAsStream(RESOURCE)) {
			if (in == null) {
				throw new IllegalStateException("Missing classpath resource " + RESOURCE);
			}
			String content = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			for (String line : content.split("\\R")) {
				String trimmed = line.trim();
				if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
					loaded.add(new Phrase(trimmed, normalize(trimmed)));
				}
			}
		} catch (IOException e) {
			throw new IllegalStateException("Cannot read " + RESOURCE, e);
		}
		return List.copyOf(loaded);
	}

	/** Lower case, diacritics removed (NFD and combining marks), ł to l, whitespace collapsed. */
	static String normalize(String text) {
		String decomposed = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD)
				.replaceAll("\\p{M}+", "")
				.replace('ł', 'l')
				.replace('Ł', 'L');
		return decomposed.toLowerCase(Locale.ROOT).replaceAll("[\\s\\u00A0]+", " ").trim();
	}
}
