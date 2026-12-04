package pl.course.copilot.llm.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.openai.core.ObjectMappers;
import com.openai.models.chat.completions.StructuredChatCompletionCreateParams;

import pl.course.copilot.llm.ModelRole;
import pl.course.copilot.llm.TestAppProperties;

/** TAC-002-01 on the built request; no network. */
class OpenRouterChatClientRequestTest {

	record Probe(String deviceSeen) {
	}

	private String bodyJson() throws Exception {
		var props = TestAppProperties.load("app.openrouter.api-key=test-key-not-used");
		var client = new OpenRouterChatClient(props, new ModelCallLogger());
		StructuredChatCompletionCreateParams<Probe> params = client.buildParams(ModelRole.IMAGE, "system text",
				List.of(UserPart.text("hello"), UserPart.jpeg(new byte[] { 1, 2, 3 })), Probe.class);
		assertThat(params.rawParams().temperature()).isEmpty();
		return ObjectMappers.jsonMapper().writeValueAsString(params.rawParams()._body());
	}

	@Test
	void requireParametersIsSetAndTemperatureAbsent() throws Exception {
		String json = bodyJson();
		assertThat(json).contains("\"provider\":{\"require_parameters\":true}");
		assertThat(json).doesNotContain("temperature");
		assertThat(json).contains("\"reasoning_effort\":\"low\"");
		assertThat(json).contains("\"response_format\"");
	}

	@Test
	void imagePartIsJpegDataUrl() throws Exception {
		assertThat(bodyJson()).contains("\"url\":\"data:image/jpeg;base64,AQID\"");
	}
}
