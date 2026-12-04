package pl.course.copilot.rules;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.config.AppProperties;

/**
 * The hand-curated known-issue catalogue (ADR-003 section 3.3, D-003-1). It is loaded from
 * {@code knowledge/known-issues.yaml} and validated against the product cards in
 * {@code <app.sample-data.dir>/kb}; any violation fails startup and names the card.
 */
@Component
public class KnownIssueCatalogue {

	static final String RESOURCE = "knowledge/known-issues.yaml";
	private static final Pattern CARD_ID = Pattern.compile("\\*\\*ID w bazie:\\*\\*\\s*(\\d+)");

	private final Map<Long, KnownIssueEntry> byProductId;

	@Autowired
	public KnownIssueCatalogue(AppProperties props) {
		this(readResource(), Path.of(props.sampleData().dir()).resolve("kb"));
	}

	public KnownIssueCatalogue(String yaml, Path kbDir) {
		this.byProductId = validate(parse(yaml), kbDir);
	}

	/** Which entry applies to the product purchased on the date (the date may be null when unknown). */
	public KnownIssueLookup lookup(long productId, LocalDate purchaseDate) {
		KnownIssueEntry entry = byProductId.get(productId);
		if (entry == null) {
			return KnownIssueLookup.noCard();
		}
		if (entry.classification() == KnownIssueClassification.NONE) {
			return new KnownIssueLookup(KnownIssueLookup.Status.NONE, entry);
		}
		if (entry.hasBatchLimit()) {
			if (purchaseDate == null) {
				return new KnownIssueLookup(KnownIssueLookup.Status.DATE_MISSING, entry);
			}
			if (!entry.batchContains(purchaseDate)) {
				return new KnownIssueLookup(KnownIssueLookup.Status.OUTSIDE_BATCH, entry);
			}
		}
		return new KnownIssueLookup(KnownIssueLookup.Status.APPLIES, entry);
	}

	/** All records ordered by product id (for the maintainers' review and tests). */
	public List<KnownIssueEntry> entries() {
		return List.copyOf(byProductId.values());
	}

	// ---- loading -------------------------------------------------------------------------------

	private static String readResource() {
		try (InputStream in = new ClassPathResource(RESOURCE).getInputStream()) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException("Cannot read " + RESOURCE, e);
		}
	}

	@SuppressWarnings("unchecked")
	private static List<KnownIssueEntry> parse(String yaml) {
		Object root;
		try {
			root = new Yaml(new SafeConstructor(new LoaderOptions())).load(yaml);
		} catch (RuntimeException e) {
			throw new IllegalStateException("Invalid " + RESOURCE + ": " + e.getMessage(), e);
		}
		if (!(root instanceof Map<?, ?> map) || !(map.get("entries") instanceof List<?> list)) {
			throw new IllegalStateException("Invalid " + RESOURCE + ": expected a top-level 'entries' list");
		}
		List<KnownIssueEntry> result = new ArrayList<>();
		int index = 0;
		for (Object item : list) {
			index++;
			if (!(item instanceof Map<?, ?> record)) {
				throw new IllegalStateException("Invalid " + RESOURCE + ": entry #" + index + " is not a mapping");
			}
			result.add(toEntry((Map<String, Object>) record, index));
		}
		return result;
	}

	private static KnownIssueEntry toEntry(Map<String, Object> r, int index) {
		String where = "entry #" + index + " (" + r.get("cardFile") + ")";
		try {
			if (!(r.get("productId") instanceof Number id)) {
				throw new IllegalStateException("productId missing or not a number");
			}
			String cardFile = text(r, "cardFile");
			String quote = text(r, "quote");
			KnownIssueClassification classification = KnownIssueClassification.valueOf(text(r, "classification"));
			LocalDate from = date(r, "batchFrom");
			LocalDate to = date(r, "batchTo");
			if (from != null && to != null && from.isAfter(to)) {
				throw new IllegalStateException("batchFrom is after batchTo");
			}
			List<ReasonCategory> related = new ArrayList<>();
			if (r.get("relatedReasonCategories") instanceof List<?> l) {
				for (Object o : l) {
					related.add(ReasonCategory.valueOf(String.valueOf(o)));
				}
			}
			Object note = r.get("note");
			return new KnownIssueEntry(id.longValue(), cardFile, classification, quote, from, to,
					List.copyOf(related), note == null ? "" : note.toString());
		} catch (IllegalArgumentException | IllegalStateException e) {
			throw new IllegalStateException("Invalid " + RESOURCE + " " + where + ": " + e.getMessage(), e);
		}
	}

	private static String text(Map<String, Object> r, String key) {
		Object v = r.get(key);
		if (v == null || v.toString().isBlank()) {
			throw new IllegalStateException(key + " is missing");
		}
		return v.toString();
	}

	private static LocalDate date(Map<String, Object> r, String key) {
		Object v = r.get(key);
		if (v == null) {
			return null;
		}
		if (!(v instanceof String s)) {
			throw new IllegalStateException(key + " must be a quoted ISO date string");
		}
		try {
			return LocalDate.parse(s);
		} catch (DateTimeParseException e) {
			throw new IllegalStateException(key + " is not an ISO date: " + s);
		}
	}

	// ---- validation against the cards ------------------------------------------------------------

	private static Map<Long, KnownIssueEntry> validate(List<KnownIssueEntry> entries, Path kbDir) {
		if (!Files.isDirectory(kbDir)) {
			throw new IllegalStateException("Product card folder not found: " + kbDir.toAbsolutePath()
					+ " (check APP_SAMPLE_DATA_DIR)");
		}
		Map<String, KnownIssueEntry> byCard = new LinkedHashMap<>();
		Map<Long, KnownIssueEntry> byId = new LinkedHashMap<>();
		for (KnownIssueEntry e : entries) {
			if (byCard.put(e.cardFile(), e) != null) {
				throw new IllegalStateException("Known-issue catalogue: more than one record for card " + e.cardFile());
			}
			if (byId.put(e.productId(), e) != null) {
				throw new IllegalStateException("Known-issue catalogue: more than one record for productId "
						+ e.productId() + " (card " + e.cardFile() + ")");
			}
		}
		List<Path> cards;
		try (Stream<Path> s = Files.list(kbDir)) {
			cards = s.filter(p -> p.getFileName().toString().endsWith(".md")).sorted().toList();
		} catch (IOException e) {
			throw new UncheckedIOException("Cannot list " + kbDir, e);
		}
		for (Path card : cards) {
			String name = card.getFileName().toString();
			KnownIssueEntry entry = byCard.remove(name);
			if (entry == null) {
				throw new IllegalStateException("Known-issue catalogue: no record for card " + name);
			}
			String content = read(card);
			Matcher m = CARD_ID.matcher(content);
			if (!m.find()) {
				throw new IllegalStateException("Card " + name + " has no 'ID w bazie' line");
			}
			long cardId = Long.parseLong(m.group(1));
			if (cardId != entry.productId()) {
				throw new IllegalStateException("Known-issue catalogue: card " + name + " has ID w bazie " + cardId
						+ " but the record says productId " + entry.productId());
			}
			if (!content.contains(entry.quote())) {
				throw new IllegalStateException("Known-issue catalogue: the quote of card " + name
						+ " is not a verbatim substring of the card: \"" + entry.quote() + "\"");
			}
		}
		if (!byCard.isEmpty()) {
			throw new IllegalStateException("Known-issue catalogue: records for missing card files in " + kbDir + ": "
					+ byCard.keySet());
		}
		return Collections.unmodifiableMap(new TreeMap<>(byId));
	}

	private static String read(Path card) {
		try {
			return Files.readString(card, StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException("Cannot read card " + card, e);
		}
	}
}
