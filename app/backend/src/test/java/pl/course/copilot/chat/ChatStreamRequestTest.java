package pl.course.copilot.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.openai.core.ObjectMappers;
import com.openai.models.chat.completions.ChatCompletionCreateParams;
import com.openai.models.chat.completions.ChatCompletionMessageParam;
import com.openai.models.chat.completions.ChatCompletionUserMessageParam;

import pl.course.copilot.llm.ModelRole;
import pl.course.copilot.llm.TestAppProperties;
import pl.course.copilot.llm.client.ModelCallLogger;
import pl.course.copilot.llm.client.OpenRouterChatClient;

/** ADR-002 section 3.1 on the built chat request (TAC-002-01); no network. */
class ChatStreamRequestTest {

	private static String body(boolean withTools) throws Exception {
		var props = TestAppProperties.load("app.openrouter.api-key=test-key-not-used");
		var client = new OpenRouterChatClient(props, new ModelCallLogger());
		ChatCompletionCreateParams params = client.buildStreamParams(ModelRole.CHAT,
				List.of(ChatCompletionMessageParam
						.ofUser(ChatCompletionUserMessageParam.builder().content("hello").build())),
				withTools ? ChatTools.definitions() : List.of());
		assertThat(params.temperature()).isEmpty();
		return ObjectMappers.jsonMapper().writeValueAsString(params._body());
	}

	@Test
	void withToolsRequireParametersIsSentAndTheThreeToolsAreDeclared() throws Exception {
		String json = body(true);
		assertThat(json).contains("\"provider\":{\"require_parameters\":true}");
		assertThat(json).contains("\"reasoning_effort\":\"low\"");
		assertThat(json).contains("get_case_order", "get_customer_history", "search_product_cards");
		assertThat(json).contains("\"maxLength\":200");
		assertThat(json).doesNotContain("temperature");
		assertThat(json).contains("\"include_usage\":true");
	}

	@Test
	void withoutToolsThereIsNoToolsFieldAndNoTemperature() throws Exception {
		String json = body(false);
		assertThat(json).doesNotContain("\"tools\"").doesNotContain("temperature");
	}
}
