package pl.course.copilot.llm.client;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import pl.course.copilot.config.AppProperties;
import pl.course.copilot.llm.LlmCallException;
import tools.jackson.databind.json.JsonMapper;

/** Decisions API client (ADR-002 section 3.1). Retries once on 429, 5xx or connection error; never on 4xx. */
public class JevClient {

	private static final Duration MIN_REMAINING_FOR_RETRY = Duration.ofSeconds(1);

	private final AppProperties props;
	private final ModelCallLogger callLogger;
	private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
	private final JsonMapper mapper = JsonMapper.builder().build();

	public JevClient(AppProperties props, ModelCallLogger callLogger) {
		this.props = props;
		this.callLogger = callLogger;
	}

	public JevResponse decide(JevRequest request, Duration deadline, String stage, String caseId) {
		Instant end = Instant.now().plus(deadline);
		String body = mapper.writeValueAsString(request);
		int attempt = 0;
		while (true) {
			attempt++;
			Duration remaining = Duration.between(Instant.now(), end);
			if (remaining.isNegative() || remaining.isZero()) {
				throw new LlmCallException("JEV_TIMEOUT", 0, "Jev deadline exhausted", null);
			}
			long start = System.nanoTime();
			int status = 0;
			String responseBody = null;
			RuntimeException failure = null;
			try {
				JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
				factory.setReadTimeout(remaining);
				record Raw(int status, String body) {
				}
				Raw raw = RestClient.builder().requestFactory(factory).build()
						.post().uri(props.openrouter().decisionsUrl())
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + props.openrouter().apiKey())
						.contentType(MediaType.APPLICATION_JSON)
						.body(body)
						.exchange((req, res) -> new Raw(res.getStatusCode().value(),
								new String(res.getBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)));
				status = raw.status();
				responseBody = raw.body();
			}
			catch (ResourceAccessException e) {
				failure = e;
			}
			long ms = (System.nanoTime() - start) / 1_000_000;
			if (failure == null && status >= 200 && status < 300) {
				JevResponse response = mapper.readValue(responseBody, JevResponse.class);
				JevResponse.Usage u = response.usage();
				callLogger.log("JEV", props.jev().model(), stage, caseId, ms, status,
						u == null ? null : u.inputTokens(), u == null ? null : u.outputTokens(),
						u == null ? null : u.cost());
				return response;
			}
			callLogger.log("JEV", props.jev().model(), stage, caseId, ms, status, null, null, null);
			boolean retryable = failure != null || status == 429 || status >= 500;
			Duration left = Duration.between(Instant.now(), end);
			if (retryable && attempt == 1 && left.compareTo(MIN_REMAINING_FOR_RETRY) >= 0) {
				continue;
			}
			if (failure != null) {
				throw new LlmCallException("JEV_CALL_FAILED", 0, "Jev call failed: connection error or timeout",
						failure);
			}
			throw new LlmCallException("JEV_HTTP_ERROR", status, "Jev call failed: HTTP " + status + " "
					+ errorMessage(responseBody), null);
		}
	}

	private String errorMessage(String responseBody) {
		try {
			var node = mapper.readTree(responseBody);
			var msg = node.path("error").path("message");
			return msg.isMissingNode() ? "" : msg.asString("");
		}
		catch (RuntimeException e) {
			return "";
		}
	}
}
