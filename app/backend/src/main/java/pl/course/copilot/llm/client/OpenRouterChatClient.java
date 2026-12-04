package pl.course.copilot.llm.client;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import com.openai.client.OpenAIClient;
import com.openai.client.okhttp.OpenAIOkHttpClient;
import com.openai.core.JsonValue;
import com.openai.core.RequestOptions;
import com.openai.core.http.StreamResponse;
import com.openai.errors.OpenAIServiceException;
import com.openai.helpers.ChatCompletionAccumulator;
import com.openai.models.ReasoningEffort;
import com.openai.models.chat.completions.ChatCompletion;
import com.openai.models.chat.completions.ChatCompletionChunk;
import com.openai.models.chat.completions.ChatCompletionMessageParam;
import com.openai.models.chat.completions.ChatCompletionStreamOptions;
import com.openai.models.chat.completions.ChatCompletionTool;
import com.openai.models.chat.completions.ChatCompletionContentPart;
import com.openai.models.chat.completions.ChatCompletionContentPartImage;
import com.openai.models.chat.completions.ChatCompletionContentPartText;
import com.openai.models.chat.completions.ChatCompletionCreateParams;
import com.openai.models.chat.completions.StructuredChatCompletion;
import com.openai.models.chat.completions.StructuredChatCompletionCreateParams;

import pl.course.copilot.config.AppProperties;
import pl.course.copilot.llm.LlmCallException;
import pl.course.copilot.llm.ModelRole;

/** One singleton OpenAIClient against OpenRouter Chat Completions (ADR-002 section 3.1). */
public class OpenRouterChatClient {

	private final AppProperties props;
	private final ModelCallLogger callLogger;
	private final OpenAIClient client;

	public OpenRouterChatClient(AppProperties props, ModelCallLogger callLogger) {
		this.props = props;
		this.callLogger = callLogger;
		String key = props.openrouter().apiKey();
		this.client = OpenAIOkHttpClient.builder()
				.apiKey(key == null || key.isBlank() ? "missing-key" : key)
				.baseUrl(props.openrouter().baseUrl())
				.maxRetries(1)
				.build();
	}

	public <T> StructuredResult<T> structured(ModelRole role, String systemPrompt, List<UserPart> userParts,
			Class<T> schema, Duration timeout) {
		return structured(role, systemPrompt, userParts, schema, timeout, null, null);
	}

	public <T> StructuredResult<T> structured(ModelRole role, String systemPrompt, List<UserPart> userParts,
			Class<T> schema, Duration timeout, String stage, String caseId) {
		StructuredChatCompletionCreateParams<T> params = buildParams(role, systemPrompt, userParts, schema);
		String model = role.modelId(props);
		long start = System.nanoTime();
		try {
			StructuredChatCompletion<T> completion = client.chat().completions().create(params,
					RequestOptions.builder().timeout(timeout).build());
			long ms = (System.nanoTime() - start) / 1_000_000;
			long prompt = completion.usage().map(u -> u.promptTokens()).orElse(0L);
			long out = completion.usage().map(u -> u.completionTokens()).orElse(0L);
			Double cost = null;
			if (completion.usage().isPresent()) {
				JsonValue c = completion.usage().get()._additionalProperties().get("cost");
				if (c != null && c.asNumber().isPresent()) {
					cost = ((Number) c.asNumber().get()).doubleValue();
				}
			}
			callLogger.log(role.name(), model, stage, caseId, ms, 200, prompt, out, cost);
			T value = completion.choices().stream().findFirst()
					.flatMap(c -> c.message().content())
					.orElseThrow(() -> new LlmCallException("LLM_EMPTY_OUTPUT", 200,
							"Model returned no parsable content for " + schema.getSimpleName(), null));
			return new StructuredResult<>(value, model, ms, prompt, out, cost);
		}
		catch (OpenAIServiceException e) {
			long ms = (System.nanoTime() - start) / 1_000_000;
			callLogger.log(role.name(), model, stage, caseId, ms, e.statusCode(), null, null, null);
			throw new LlmCallException("LLM_HTTP_ERROR", e.statusCode(),
					"OpenRouter chat call failed: HTTP " + e.statusCode(), e);
		}
		catch (LlmCallException e) {
			throw e;
		}
		catch (RuntimeException e) {
			long ms = (System.nanoTime() - start) / 1_000_000;
			callLogger.log(role.name(), model, stage, caseId, ms, 0, null, null, null);
			throw new LlmCallException("LLM_CALL_FAILED", 0,
					"OpenRouter chat call failed: " + e.getClass().getSimpleName(), e);
		}
	}

	/**
	 * What a streamed chat request ended with. {@code completion} is the accumulated answer (text and tool calls) and is
	 * null when {@code stopped}: the chunk handler asked to stop and the stream was closed.
	 */
	public record ChatStreamResult(ChatCompletion completion, boolean stopped, long latencyMs) {
	}

	/**
	 * Opens one streamed Chat Completions request (ADR-002 sections 3.1 and 3.7) and feeds every chunk to
	 * {@code onChunk}; the handler returns false to stop, which closes the stream (a client that went away). The tools
	 * are optional; {@code provider.require_parameters=true} is sent only when there are tools, and no temperature is
	 * ever set. One {@link ModelCallLogger} line is written when the stream ends, whatever the outcome.
	 *
	 * @throws LlmCallException on an HTTP error, a broken stream or an in-stream provider error
	 */
	public ChatStreamResult streamChat(ModelRole role, String caseId, List<ChatCompletionMessageParam> messages,
			List<ChatCompletionTool> tools, Duration timeout, Predicate<ChatCompletionChunk> onChunk) {
		ChatCompletionCreateParams params = buildStreamParams(role, messages, tools);
		String model = role.modelId(props);
		long start = System.nanoTime();
		long prompt = 0;
		long out = 0;
		Double cost = null;
		int status = 200;
		try (StreamResponse<ChatCompletionChunk> stream = client.chat().completions().createStreaming(params,
				RequestOptions.builder().timeout(timeout).build())) {
			ChatCompletionAccumulator accumulator = ChatCompletionAccumulator.create();
			boolean stopped = false;
			Iterator<ChatCompletionChunk> chunks = stream.stream().iterator();
			while (chunks.hasNext()) {
				ChatCompletionChunk chunk = chunks.next();
				JsonValue error = chunk._additionalProperties().get("error");
				if (error != null && !error.isNull() && !error.isMissing()) {
					status = 502;
					throw new LlmCallException("LLM_STREAM_ERROR", 502, "OpenRouter reported an error in the stream",
							null);
				}
				accumulator.accumulate(chunk);
				if (chunk.usage().isPresent()) {
					prompt = chunk.usage().get().promptTokens();
					out = chunk.usage().get().completionTokens();
					JsonValue c = chunk.usage().get()._additionalProperties().get("cost");
					if (c != null && c.asNumber().isPresent()) {
						cost = ((Number) c.asNumber().get()).doubleValue();
					}
				}
				if (!onChunk.test(chunk)) {
					stopped = true;
					break;
				}
			}
			long ms = (System.nanoTime() - start) / 1_000_000;
			if (stopped) {
				return new ChatStreamResult(null, true, ms);
			}
			return new ChatStreamResult(accumulator.chatCompletion(), false, ms);
		}
		catch (OpenAIServiceException e) {
			status = e.statusCode();
			throw new LlmCallException("LLM_HTTP_ERROR", e.statusCode(),
					"OpenRouter chat stream failed: HTTP " + e.statusCode(), e);
		}
		catch (LlmCallException e) {
			throw e;
		}
		catch (RuntimeException e) {
			status = 0;
			throw new LlmCallException("LLM_CALL_FAILED", 0,
					"OpenRouter chat stream failed: " + e.getClass().getSimpleName(), e);
		}
		finally {
			callLogger.log(role.name(), model, "CHAT", caseId, (System.nanoTime() - start) / 1_000_000, status, prompt,
					out, cost);
		}
	}

	/** Public so a unit test can assert the streamed request without any network. */
	public ChatCompletionCreateParams buildStreamParams(ModelRole role, List<ChatCompletionMessageParam> messages,
			List<ChatCompletionTool> tools) {
		ChatCompletionCreateParams.Builder b = ChatCompletionCreateParams.builder()
				.model(role.modelId(props))
				.reasoningEffort(ReasoningEffort.of(role.reasoningEffort(props)))
				.messages(messages)
				.streamOptions(ChatCompletionStreamOptions.builder().includeUsage(true).build());
		if (tools != null && !tools.isEmpty()) {
			b.tools(tools);
			b.putAdditionalBodyProperty("provider", JsonValue.from(Map.of("require_parameters", true)));
		}
		return b.build();
	}

	/** Package-visible so a unit test can assert TAC-002-01 on the built request without any network. */
	<T> StructuredChatCompletionCreateParams<T> buildParams(ModelRole role, String systemPrompt,
			List<UserPart> userParts, Class<T> schema) {
		List<ChatCompletionContentPart> parts = new ArrayList<>();
		for (UserPart p : userParts) {
			switch (p) {
				case UserPart.Text t -> parts.add(ChatCompletionContentPart.ofText(
						ChatCompletionContentPartText.builder().text(t.text()).build()));
				case UserPart.Jpeg j -> parts.add(ChatCompletionContentPart.ofImageUrl(
						ChatCompletionContentPartImage.builder()
								.imageUrl(ChatCompletionContentPartImage.ImageUrl.builder().url(j.dataUrl()).build())
								.build()));
			}
		}
		// a response format is always used, so require_parameters is always sent; temperature is never set
		return ChatCompletionCreateParams.builder()
				.responseFormat(schema)
				.model(role.modelId(props))
				.reasoningEffort(ReasoningEffort.of(role.reasoningEffort(props)))
				.addSystemMessage(systemPrompt)
				.addUserMessageOfArrayOfContentParts(parts)
				.putAdditionalBodyProperty("provider", JsonValue.from(Map.of("require_parameters", true)))
				.build();
	}
}
