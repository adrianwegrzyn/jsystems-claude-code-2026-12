package pl.course.copilot.llm.preflight;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import pl.course.copilot.config.AppProperties;
import pl.course.copilot.llm.ModelRole;
import pl.course.copilot.llm.client.JevClient;
import pl.course.copilot.llm.client.JevQuestion;
import pl.course.copilot.llm.client.JevRequest;
import pl.course.copilot.llm.client.JevResponse;
import pl.course.copilot.llm.client.ModelCallLogger;
import pl.course.copilot.llm.client.OpenRouterChatClient;
import pl.course.copilot.llm.client.UserPart;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * ADR-002 section 3.1 PreflightCheck. Used by the Failsafe launcher listener (fails the build) and at application
 * startup (fails startup). Steps: (a) key present, (b) configured models exist, (c) the image model accepts images,
 * (d) one real Chat Completions call and one real Decisions call.
 */
public class PreflightCheck {

	record Ping(boolean ok) {
	}

	private final AppProperties props;
	private final JsonMapper mapper = JsonMapper.builder().build();

	public PreflightCheck(AppProperties props) {
		this.props = props;
	}

	/** @param liveCalls whether to run step (d), which costs a few cents */
	public void run(boolean liveCalls) {
		String key = props.openrouter().apiKey();
		if (key == null || key.isBlank()) {
			throw new PreflightException("OPENROUTER_API_KEY is not set. Put it in the environment or in the "
					+ "repository .env file (see .env.example).");
		}
		Map<String, JsonNode> llmModels = fetchModels(props.openrouter().baseUrl() + "/models");
		String jevBase = props.openrouter().baseUrl() + "/models?output_modalities=decisions";
		Map<String, JsonNode> jevModels = fetchModels(jevBase);

		requireModel(llmModels, "IMAGE_MODEL", props.models().image(), "OpenRouter models");
		requireModel(llmModels, "AGENT_MODEL", props.models().agent(), "OpenRouter models");
		requireModel(llmModels, "ANALYTICS_MODEL", props.models().analytics(), "OpenRouter models");
		requireModel(jevModels, "JEV_MODEL", props.jev().model(), "OpenRouter decisions models");

		JsonNode image = llmModels.get(props.models().image());
		boolean acceptsImages = StreamSupport
				.stream(image.path("architecture").path("input_modalities").spliterator(), false)
				.anyMatch(n -> "image".equals(n.asString("")));
		if (!acceptsImages) {
			throw new PreflightException("IMAGE_MODEL '" + props.models().image()
					+ "' does not list 'image' among its input modalities in OpenRouter");
		}
		if (liveCalls) {
			liveCalls();
		}
	}

	private void requireModel(Map<String, JsonNode> models, String property, String id, String where) {
		if (!models.containsKey(id)) {
			throw new PreflightException(property + " '" + id + "' not found in " + where);
		}
	}

	private Map<String, JsonNode> fetchModels(String url) {
		try {
			JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
					HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
			factory.setReadTimeout(Duration.ofSeconds(20));
			String body = RestClient.builder().requestFactory(factory).build().get().uri(url)
					.header(HttpHeaders.AUTHORIZATION, "Bearer " + props.openrouter().apiKey())
					.retrieve().body(String.class);
			Map<String, JsonNode> result = new LinkedHashMap<>();
			for (JsonNode m : mapper.readTree(body).path("data")) {
				result.put(m.path("id").asString(""), m);
			}
			return result;
		}
		catch (RuntimeException e) {
			throw new PreflightException("Cannot list models from " + url + ": " + e.getClass().getSimpleName()
					+ " (check OPENROUTER_API_KEY and network access)", e);
		}
	}

	private void liveCalls() {
		ModelCallLogger logger = new ModelCallLogger();
		OpenRouterChatClient chat = new OpenRouterChatClient(props, logger);
		Set<String> done = new java.util.HashSet<>();
		for (ModelRole role : List.of(ModelRole.IMAGE, ModelRole.AGENT, ModelRole.ANALYTICS)) {
			String model = role.modelId(props);
			if (!done.add(model)) {
				continue;
			}
			try {
				chat.structured(role, "Answer with the JSON object {\"ok\": true}.",
						List.of(UserPart.text("Ping.")), Ping.class, Duration.ofSeconds(60), "PREFLIGHT", null);
			}
			catch (RuntimeException e) {
				throw new PreflightException("Live Chat Completions call failed for " + role + " model '" + model
						+ "': " + e.getMessage(), e);
			}
		}
		try {
			JevResponse r = new JevClient(props, logger).decide(
					new JevRequest(props.jev().model(), "The sky is blue.",
							Map.of("q", JevQuestion.noul("The state says the sky has a color.")), null, null),
					Duration.ofSeconds(30), "PREFLIGHT", null);
			if (r.answers() == null || !r.answers().containsKey("q")) {
				throw new PreflightException("Live Decisions call for JEV_MODEL '" + props.jev().model()
						+ "' returned no answer");
			}
		}
		catch (PreflightException e) {
			throw e;
		}
		catch (RuntimeException e) {
			throw new PreflightException("Live Decisions call failed for JEV_MODEL '" + props.jev().model() + "': "
					+ e.getMessage(), e);
		}
	}
}
