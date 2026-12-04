package pl.course.copilot.llm.prompt;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import pl.course.copilot.common.CaseType;

/**
 * Loads the Polish prompt templates and company policies from the classpath at construction (application startup) and
 * fails fast, naming the path, when any file is missing or empty (ADR-002 3.1). Templates use {@code {{name}}}
 * placeholders; the first line of each file is a comment {@code <!-- placeholders: a, b -->} that declares them.
 */
@Component
public class PromptLibrary {

	private static final Pattern HEADER = Pattern.compile("\\A<!--\\s*placeholders:(.*?)-->[ \\t]*\\R?", Pattern.DOTALL);
	private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{([A-Za-z][A-Za-z0-9_]*)}}");

	private final Map<PromptId, String> templates = new EnumMap<>(PromptId.class);
	private final Map<PromptId, Set<String>> placeholders = new EnumMap<>(PromptId.class);
	private final Map<CaseType, String> policies = new EnumMap<>(CaseType.class);

	public PromptLibrary() {
		this(defaultPromptPaths(), defaultPolicyPaths());
	}

	public PromptLibrary(Map<PromptId, String> promptPaths, Map<CaseType, String> policyPaths) {
		for (PromptId id : PromptId.values()) {
			String path = promptPaths.get(id);
			if (path == null) {
				throw new IllegalStateException("No resource path configured for prompt " + id);
			}
			parseTemplate(id, path, load(path));
		}
		for (CaseType type : CaseType.values()) {
			String path = policyPaths.get(type);
			if (path == null) {
				throw new IllegalStateException("No resource path configured for the policy of " + type);
			}
			policies.put(type, load(path).strip());
		}
	}

	public static Map<PromptId, String> defaultPromptPaths() {
		Map<PromptId, String> paths = new EnumMap<>(PromptId.class);
		for (PromptId id : PromptId.values()) {
			paths.put(id, id.path());
		}
		return paths;
	}

	public static Map<CaseType, String> defaultPolicyPaths() {
		Map<CaseType, String> paths = new EnumMap<>(CaseType.class);
		paths.put(CaseType.RETURN, "policies/returns-policy.md");
		paths.put(CaseType.COMPLAINT, "policies/complaints-policy.md");
		return paths;
	}

	/** The template body without its header comment. */
	public String template(PromptId id) {
		return templates.get(id);
	}

	/** Placeholder names declared in the header and verified against the body at load time. */
	public Set<String> placeholders(PromptId id) {
		return placeholders.get(id);
	}

	public String policy(CaseType type) {
		return policies.get(type);
	}

	/** Replaces every {@code {{name}}}; fails when a placeholder stays unfilled or an unknown value is passed. */
	public String fill(PromptId id, Map<String, String> values) {
		Set<String> declared = placeholders.get(id);
		List<String> unknown = new ArrayList<>();
		for (String key : values.keySet()) {
			if (!declared.contains(key)) {
				unknown.add(key);
			}
		}
		if (!unknown.isEmpty()) {
			throw new IllegalArgumentException("Unknown placeholder(s) for " + id + ": " + unknown);
		}
		List<String> missing = new ArrayList<>();
		for (String name : declared) {
			if (values.get(name) == null) {
				missing.add(name);
			}
		}
		if (!missing.isEmpty()) {
			throw new IllegalArgumentException("Unfilled placeholder(s) for " + id + ": " + missing);
		}
		Matcher m = PLACEHOLDER.matcher(templates.get(id));
		StringBuilder out = new StringBuilder();
		while (m.find()) {
			m.appendReplacement(out, Matcher.quoteReplacement(values.get(m.group(1))));
		}
		m.appendTail(out);
		return out.toString();
	}

	private void parseTemplate(PromptId id, String path, String raw) {
		Matcher header = HEADER.matcher(raw);
		if (!header.find()) {
			throw new IllegalStateException("Prompt " + path + " lacks the '<!-- placeholders: ... -->' header line");
		}
		Set<String> declared = new LinkedHashSet<>();
		for (String part : header.group(1).split(",")) {
			if (!part.isBlank()) {
				declared.add(part.strip());
			}
		}
		String body = raw.substring(header.end()).strip();
		Set<String> used = new LinkedHashSet<>();
		Matcher m = PLACEHOLDER.matcher(body);
		while (m.find()) {
			used.add(m.group(1));
		}
		if (!used.equals(declared)) {
			throw new IllegalStateException(
					"Prompt " + path + " declares placeholders " + declared + " but uses " + used);
		}
		if (body.isEmpty()) {
			throw new IllegalStateException("Prompt resource is empty: " + path);
		}
		templates.put(id, body);
		placeholders.put(id, Collections.unmodifiableSet(declared));
	}

	private static String load(String path) {
		try (InputStream in = PromptLibrary.class.getClassLoader().getResourceAsStream(path)) {
			if (in == null) {
				throw new IllegalStateException("Missing classpath resource: " + path);
			}
			String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			if (text.isBlank()) {
				throw new IllegalStateException("Resource is empty: " + path);
			}
			return text;
		}
		catch (IOException e) {
			throw new IllegalStateException("Cannot read classpath resource: " + path, e);
		}
	}
}
