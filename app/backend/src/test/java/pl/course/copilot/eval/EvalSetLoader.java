package pl.course.copilot.eval;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import pl.course.copilot.common.Decision;
import pl.course.copilot.common.NextStep;

/** Reads {@code eval-cases.yaml} and {@code eval-image-labels.yaml} and checks them before any model call. */
public final class EvalSetLoader {

	private static final Set<String> DAMAGE = Set.of("yes", "no", "unclear");
	private static final Set<String> USE = Set.of("none", "minor", "clear");
	private static final Set<String> COMPLETE = Set.of("yes", "no", "unknown");

	private EvalSetLoader() {
	}

	public static EvalSet load(Path casesFile, Path labelsFile, Path imageDir) {
		try {
			EvalSet set = parse(Files.readString(casesFile, StandardCharsets.UTF_8),
					Files.readString(labelsFile, StandardCharsets.UTF_8));
			validate(set, imageDir);
			return set;
		}
		catch (IOException e) {
			throw new EvalSetException("Cannot read the evaluation files: " + e.getMessage());
		}
	}

	@SuppressWarnings("unchecked")
	public static EvalSet parse(String casesYaml, String labelsYaml) {
		Object casesRoot = yaml().load(casesYaml);
		if (!(casesRoot instanceof List<?> list)) {
			throw new EvalSetException("eval-cases.yaml must be a list of cases");
		}
		List<EvalCase> cases = new ArrayList<>();
		for (Object o : list) {
			Map<String, Object> m = (Map<String, Object>) o;
			Map<String, Object> expected = m.get("expected") == null ? Map.of() : (Map<String, Object>) m.get("expected");
			Map<String, Object> form = new LinkedHashMap<>((Map<String, Object>) m.get("form"));
			cases.add(new EvalCase(str(m.get("id")), str(m.get("title")), date(m.get("businessDate")), form,
					str(m.get("image")), enumOf(Decision.class, expected.get("decision"), m),
					enumOf(NextStep.class, expected.get("nextStep"), m), str(expected.get("reasonPl")),
					enumOf(Gate.class, m.get("gate"), m), enumOf(LabelSource.class, m.get("labelSource"), m),
					Boolean.TRUE.equals(m.get("assumesNoUserDamage"))));
		}
		Map<String, PhotoLabel> labels = new LinkedHashMap<>();
		Object labelsRoot = yaml().load(labelsYaml);
		if (labelsRoot instanceof Map<?, ?> root && root.get("photos") instanceof Map<?, ?> photos) {
			for (Map.Entry<?, ?> e : photos.entrySet()) {
				Map<String, Object> p = (Map<String, Object>) e.getValue();
				labels.put(String.valueOf(e.getKey()), new PhotoLabel(str(p.get("visibleUserDamage")),
						str(p.get("signsOfUse")), str(p.get("appearsComplete"))));
			}
		}
		return new EvalSet(List.copyOf(cases), Map.copyOf(labels));
	}

	/** Collects every problem and throws one exception that lists them all. */
	public static void validate(EvalSet set, Path imageDir) {
		List<String> problems = new ArrayList<>();

		List<String> humanUnlabelled = new ArrayList<>();
		List<String> otherUnset = new ArrayList<>();
		for (EvalCase c : set.cases()) {
			if (c.expectedDecision() == null || c.expectedNextStep() == null) {
				(c.labelSource() == LabelSource.HUMAN_IMAGE ? humanUnlabelled : otherUnset).add(c.id());
			}
		}
		if (!humanUnlabelled.isEmpty()) {
			problems.add("HUMAN_IMAGE cases without expected decision/nextStep (label them first): "
					+ String.join(", ", humanUnlabelled));
		}
		if (!otherUnset.isEmpty()) {
			problems.add("Cases without expected decision/nextStep: " + String.join(", ", otherUnset));
		}

		for (Map.Entry<String, PhotoLabel> e : new java.util.TreeMap<>(set.labels()).entrySet()) {
			check(problems, e.getKey(), "visibleUserDamage", e.getValue().visibleUserDamage(), DAMAGE);
			check(problems, e.getKey(), "signsOfUse", e.getValue().signsOfUse(), USE);
			check(problems, e.getKey(), "appearsComplete", e.getValue().appearsComplete(), COMPLETE);
		}

		for (EvalCase c : set.cases()) {
			if (c.image() == null || !Files.isRegularFile(imageDir.resolve(c.image()))) {
				problems.add("Case " + c.id() + " references image " + c.image() + " which does not exist in " + imageDir);
			}
			PhotoLabel label = c.image() == null ? null : set.labels().get(c.image());
			if (label == null) {
				problems.add("Case " + c.id() + " references photo " + c.image() + " without a label entry");
			}
			else if (c.assumesNoUserDamage() && !"no".equals(label.visibleUserDamage())) {
				problems.add("Case " + c.id() + " assumes no user damage but photo " + c.image()
						+ " is labelled visibleUserDamage=" + label.visibleUserDamage());
			}
		}
		if (!problems.isEmpty()) {
			throw new EvalSetException(problems);
		}
	}

	private static void check(List<String> problems, String photo, String field, String value, Set<String> allowed) {
		if (value == null) {
			problems.add("Photo label " + photo + "." + field + " is not set");
		}
		else if (!allowed.contains(value)) {
			problems.add("Photo label " + photo + "." + field + " has value '" + value + "', allowed: " + allowed);
		}
	}

	private static Yaml yaml() {
		return new Yaml(new SafeConstructor(new LoaderOptions()));
	}

	private static String str(Object o) {
		return o == null ? null : String.valueOf(o);
	}

	private static LocalDate date(Object o) {
		if (o == null) {
			return null;
		}
		if (o instanceof Date d) {
			return d.toInstant().atZone(ZoneOffset.UTC).toLocalDate();
		}
		return LocalDate.parse(String.valueOf(o));
	}

	private static <E extends Enum<E>> E enumOf(Class<E> type, Object value, Map<String, Object> caseMap) {
		if (value == null) {
			return null;
		}
		try {
			return Enum.valueOf(type, String.valueOf(value));
		}
		catch (IllegalArgumentException e) {
			throw new EvalSetException("Case " + caseMap.get("id") + ": invalid " + type.getSimpleName() + " value '"
					+ value + "'");
		}
	}
}
