package pl.course.copilot.eval;

import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** {@code eval-report.json}: the whole report including the full threshold sweep. */
public final class JsonReport {

	private static final JsonMapper MAPPER = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

	private JsonReport() {
	}

	public static String render(EvalReport report) {
		return MAPPER.writeValueAsString(report);
	}
}
