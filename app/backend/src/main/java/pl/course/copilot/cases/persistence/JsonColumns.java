package pl.course.copilot.cases.persistence;

import org.springframework.stereotype.Component;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Reads and writes JSON columns as whole documents with the Spring-managed mapper. */
@Component
public class JsonColumns {

	private final JsonMapper mapper;

	public JsonColumns(JsonMapper mapper) {
		this.mapper = mapper;
	}

	public String write(Object value) {
		return value == null ? null : mapper.writeValueAsString(value);
	}

	public <T> T read(String text, Class<T> type) {
		return text == null ? null : mapper.readValue(text, type);
	}

	public <T> T read(String text, TypeReference<T> type) {
		return text == null ? null : mapper.readValue(text, type);
	}

	public JsonNode tree(String text) {
		return text == null ? null : mapper.readTree(text);
	}
}
