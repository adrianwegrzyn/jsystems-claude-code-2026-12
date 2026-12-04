package pl.course.copilot.cases.submit;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;

import org.springframework.mock.web.MockMultipartFile;

import pl.course.copilot.cases.persistence.CaseImageRepository;
import pl.course.copilot.cases.persistence.CaseRepository;
import pl.course.copilot.cases.persistence.ChatMessageRepository;
import pl.course.copilot.cases.persistence.StageRunRepository;
import pl.course.copilot.cases.pipeline.CasePipeline;
import pl.course.copilot.config.AppProperties;
import pl.course.copilot.decision.DecisionPrecedence;
import pl.course.copilot.llm.agent.DecisionAgent;
import pl.course.copilot.llm.client.JevClient;
import pl.course.copilot.llm.guard.InjectionDetector;
import pl.course.copilot.llm.image.ImageAnalyzer;
import pl.course.copilot.llm.jev.JevJudge;
import pl.course.copilot.rules.RuleEngine;
import pl.course.copilot.sampledata.OrderLookupService;
import pl.course.copilot.sampledata.SampleDataRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Shared base for the case pipeline ITs: the full application context (real OpenRouter and Jev beans, nothing mocked),
 * a real HTTP server on a random port, the migrated SQLite database, and a JDK HttpClient that reads SSE lines.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public abstract class SubmitItSupport {

	protected static final Path EXAMPLES = Path.of("../../assets/example-images");

	@LocalServerPort
	protected int port;

	@Autowired
	protected JdbcClient jdbc;

	@Autowired
	protected JsonMapper json;

	@Autowired
	protected AppProperties props;

	@Autowired
	protected SubmissionIntake intake;

	@Autowired
	protected CaseRepository cases;

	@Autowired
	protected StageRunRepository stageRuns;

	@Autowired
	protected ChatMessageRepository messages;

	@Autowired
	protected CaseImageRepository caseImages;

	@Autowired
	protected SampleDataRepository sampleData;

	@Autowired
	protected OrderLookupService orderLookup;

	@Autowired
	protected RuleEngine ruleEngine;

	@Autowired
	protected ImageAnalyzer imageAnalyzer;

	@Autowired
	protected JevClient jevClient;

	@Autowired
	protected DecisionAgent decisionAgent;

	@Autowired
	protected DecisionPrecedence precedence;

	@Autowired
	protected InjectionDetector injectionDetector;

	/** One SSE event: {@code event:} name and the {@code data:} text. */
	public record SseEvent(String name, String data) {
		public JsonNode tree(JsonMapper mapper) {
			return mapper.readTree(data);
		}
	}

	/** A finished or interrupted SSE exchange: events, heartbeat comments, and the elapsed time. */
	public record Stream(int status, List<SseEvent> events, List<String> comments, long elapsedMs, String body) {
		public List<String> names() {
			return events.stream().map(SseEvent::name).toList();
		}
	}

	/** A real order of the sample data with exactly one item. */
	public record OrderRow(long orderId, long itemId, String productName, String category, String orderDate,
			String status) {
	}

	protected String baseUrl() {
		return "http://localhost:" + port;
	}

	protected static byte[] example(String file) {
		try {
			return Files.readAllBytes(EXAMPLES.resolve(file));
		}
		catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	// ---- order picks (SQL on the migrated sample data) ----

	protected OrderRow singleItemOrder(String status, String orderDate) {
		return jdbc.sql("""
				SELECT o.id, i.id, p.name, p.category, o.order_date, o.status
				FROM orders o JOIN order_items i ON i.order_id = o.id JOIN products p ON p.id = i.product_id
				WHERE o.status = :status AND (:date IS NULL OR o.order_date = :date)
				  AND (SELECT count(*) FROM order_items x WHERE x.order_id = o.id) = 1
				ORDER BY o.order_date DESC, o.id LIMIT 1""")
				.param("status", status).param("date", orderDate)
				.query((rs, n) -> new OrderRow(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4),
						rs.getString(5), rs.getString(6)))
				.single();
	}

	protected long orderWithItems(int items) {
		return jdbc.sql("SELECT order_id FROM order_items GROUP BY order_id HAVING count(*) = :n ORDER BY order_id LIMIT 1")
				.param("n", items).query(Long.class).single();
	}

	protected long itemOfOtherOrder(long notOrderId) {
		return jdbc.sql("SELECT min(id) FROM order_items WHERE order_id <> :o").param("o", notOrderId)
				.query(Long.class).single();
	}

	protected static String categoryCode(String sampleCategory) {
		return pl.course.copilot.common.EquipmentCategory.fromSampleValue(sampleCategory).code();
	}

	// ---- case JSON ----

	/** A valid complaint form on the given order (values come from the order, nothing about a photo). */
	protected Map<String, Object> complaintOn(OrderRow o, String description) {
		Map<String, Object> form = new LinkedHashMap<>();
		form.put("type", "COMPLAINT");
		form.put("orderNumber", String.valueOf(o.orderId()));
		form.put("orderItemId", o.itemId());
		form.put("equipmentCategory", categoryCode(o.category()));
		form.put("modelName", o.productName());
		form.put("purchaseDate", o.orderDate());
		form.put("reasonCategory", "BATTERY_ISSUE");
		form.put("description", description);
		form.put("continueWithoutOrder", false);
		return form;
	}

	protected Map<String, Object> returnOn(OrderRow o, String description) {
		Map<String, Object> form = complaintOn(o, description);
		form.put("type", "RETURN");
		form.put("reasonCategory", "CHANGED_MIND");
		return form;
	}

	// ---- multipart ----

	/** One multipart part. {@code filename} null makes it a plain field. */
	public record Part(String name, String filename, String contentType, byte[] content) {
	}

	protected Part casePart(Object form) {
		return new Part("case", null, "application/json", json.writeValueAsString(form).getBytes(StandardCharsets.UTF_8));
	}

	protected static Part imagePart(String filename, String contentType, byte[] bytes) {
		return new Part("image", filename, contentType, bytes);
	}

	private static HttpRequest.BodyPublisher multipart(String boundary, List<Part> parts) {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		for (Part p : parts) {
			StringBuilder head = new StringBuilder("--").append(boundary).append("\r\n");
			head.append("Content-Disposition: form-data; name=\"").append(p.name()).append('"');
			if (p.filename() != null) {
				head.append("; filename=\"").append(p.filename()).append('"');
			}
			head.append("\r\n");
			if (p.contentType() != null) {
				head.append("Content-Type: ").append(p.contentType()).append("\r\n");
			}
			head.append("\r\n");
			out.writeBytes(head.toString().getBytes(StandardCharsets.UTF_8));
			out.writeBytes(p.content());
			out.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
		}
		out.writeBytes(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
		return HttpRequest.BodyPublishers.ofByteArray(out.toByteArray());
	}

	protected HttpRequest submitRequest(List<Part> parts) {
		String boundary = "----t15" + UUID.randomUUID().toString().replace("-", "");
		return HttpRequest.newBuilder(URI.create(baseUrl() + "/api/cases"))
				.header("Content-Type", "multipart/form-data; boundary=" + boundary)
				.header("Accept", "text/event-stream")
				.timeout(Duration.ofMinutes(4))
				.POST(multipart(boundary, parts)).build();
	}

	protected HttpRequest retryRequest(long caseId) {
		return HttpRequest.newBuilder(URI.create(baseUrl() + "/api/cases/" + caseId + "/retry"))
				.header("Accept", "text/event-stream").timeout(Duration.ofMinutes(4))
				.POST(HttpRequest.BodyPublishers.noBody()).build();
	}

	/** A non-stream answer (400 / 409 problem+json). */
	public record Plain(int status, String contentType, String body) {
	}

	protected Plain sendPlain(HttpRequest request) {
		try {
			HttpResponse<String> r = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
			return new Plain(r.statusCode(), r.headers().firstValue("Content-Type").orElse(""), r.body());
		}
		catch (IOException e) {
			throw new IllegalStateException(e);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

	/** Posts the submission and returns the problem+json answer (the request must fail validation). */
	protected JsonNode submitExpecting400(List<Part> parts) {
		Plain r = sendPlain(submitRequest(parts));
		org.assertj.core.api.Assertions.assertThat(r.status()).as(r.body()).isEqualTo(400);
		org.assertj.core.api.Assertions.assertThat(r.contentType()).startsWith("application/problem+json");
		return json.readTree(r.body());
	}

	// ---- SSE reading ----

	/** Reads the stream to its end (the server completes the emitter after {@code done} or {@code error}). */
	protected Stream readAll(HttpRequest request) {
		long start = System.nanoTime();
		try {
			HttpResponse<InputStream> r = HttpClient.newHttpClient().send(request,
					HttpResponse.BodyHandlers.ofInputStream());
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(r.body(), StandardCharsets.UTF_8))) {
				List<SseEvent> events = new ArrayList<>();
				List<String> comments = new ArrayList<>();
				StringBuilder raw = new StringBuilder();
				String name = null;
				StringBuilder data = new StringBuilder();
				String line;
				while ((line = reader.readLine()) != null) {
					raw.append(line).append('\n');
					if (line.isEmpty()) {
						if (name != null || data.length() > 0) {
							events.add(new SseEvent(name, data.toString()));
						}
						name = null;
						data.setLength(0);
					}
					else if (line.startsWith(":")) {
						comments.add(line);
					}
					else if (line.startsWith("event:")) {
						name = line.substring(6).trim();
					}
					else if (line.startsWith("data:")) {
						if (data.length() > 0) {
							data.append('\n');
						}
						data.append(line.substring(5).trim());
					}
				}
				return new Stream(r.statusCode(), events, comments, (System.nanoTime() - start) / 1_000_000,
						raw.toString());
			}
		}
		catch (IOException e) {
			throw new IllegalStateException(e);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

	/** Reads until the first event with the given name, then closes the connection (a client that goes away). */
	protected SseEvent readUntilThenClose(HttpRequest request, String eventName) {
		try {
			HttpResponse<InputStream> r = HttpClient.newHttpClient().send(request,
					HttpResponse.BodyHandlers.ofInputStream());
			BufferedReader reader = new BufferedReader(new InputStreamReader(r.body(), StandardCharsets.UTF_8));
			String name = null;
			StringBuilder data = new StringBuilder();
			String line;
			while ((line = reader.readLine()) != null) {
				if (line.isEmpty()) {
					if (eventName.equals(name)) {
						reader.close();
						return new SseEvent(name, data.toString());
					}
					name = null;
					data.setLength(0);
				}
				else if (line.startsWith("event:")) {
					name = line.substring(6).trim();
				}
				else if (line.startsWith("data:")) {
					data.append(line.substring(5).trim());
				}
			}
			throw new IllegalStateException("Stream ended without an event named " + eventName);
		}
		catch (IOException e) {
			throw new IllegalStateException(e);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

	// ---- database reads ----

	protected String caseStatus(long caseId) {
		return jdbc.sql("SELECT status FROM cases WHERE id = :id").param("id", caseId).query(String.class).single();
	}

	/** Polls until the case leaves PROCESSING; returns the final status. */
	protected String awaitNotProcessing(long caseId, Duration max) {
		long end = System.nanoTime() + max.toNanos();
		String status = caseStatus(caseId);
		while ("PROCESSING".equals(status) && System.nanoTime() < end) {
			try {
				Thread.sleep(500);
			}
			catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IllegalStateException(e);
			}
			status = caseStatus(caseId);
		}
		return status;
	}

	public record RunRow(String stage, int attempt, String status, String errorCode, String errorMessage, String model,
			Long latencyMs) {
		@Override
		public String toString() {
			return stage + "#" + attempt + " " + status + (errorCode == null ? "" : " " + errorCode) + " model="
					+ model + " latencyMs=" + latencyMs;
		}
	}

	protected List<RunRow> runs(long caseId) {
		return jdbc.sql("""
				SELECT stage, attempt, status, error_code, error_message, model_id, latency_ms FROM stage_runs
				WHERE case_id = :id ORDER BY id""")
				.param("id", caseId)
				.query((rs, n) -> new RunRow(rs.getString(1), rs.getInt(2), rs.getString(3), rs.getString(4),
						rs.getString(5), rs.getString(6), rs.getObject(7) == null ? null : rs.getLong(7)))
				.list();
	}

	/** Inserts a case the way the controller does (validation, normalised image), without starting a pipeline. */
	protected long createCase(Map<String, Object> form, String imageFile) {
		SubmissionIntake.Accepted a = intake.accept(json.writeValueAsString(form),
				List.of(new MockMultipartFile("image", imageFile, "image/jpeg", example(imageFile))));
		return cases.insert(a.newCase(), a.image());
	}

	/** A pipeline over the real beans, except for the given IMAGE and JEV stage objects. */
	protected CasePipeline pipeline(ImageAnalyzer image, JevJudge jev) {
		return new CasePipeline(cases, stageRuns, messages, caseImages, sampleData, orderLookup, ruleEngine, image, jev,
				decisionAgent, precedence, injectionDetector, json);
	}

	/** The application properties with other stage timeouts or models, for a component-level real failure. */
	protected AppProperties propsWith(java.time.Duration jevTimeout, String imageModel) {
		AppProperties.Timeouts t = props.timeouts();
		AppProperties.Models m = props.models();
		return new AppProperties(props.businessDate(), props.limits(), props.image(), props.jev(),
				new AppProperties.Timeouts(t.image(), jevTimeout == null ? t.jev() : jevTimeout, t.agent(),
						t.chatFirstToken(), t.chatTotal()),
				imageModel == null ? m : new AppProperties.Models(imageModel, m.agent(), m.analytics(),
						m.imageReasoningEffort(), m.agentReasoningEffort(), m.chatReasoningEffort(),
						m.analyticsReasoningEffort()),
				props.openrouter(), props.analytics(), props.features(),
				props.db(), props.sampleData());
	}

	protected LocalDate businessDate() {
		return props.businessDate();
	}

	/** Prints the transcript of a stream (event names and data; no image bytes are ever in a stream). */
	protected static void print(String title, Stream s) {
		System.out.println("=== SSE " + title + " | HTTP " + s.status() + " | " + s.elapsedMs() + " ms ===");
		for (SseEvent e : s.events()) {
			System.out.println("event: " + e.name() + "\ndata: " + e.data() + "\n");
		}
		System.out.println("=== END SSE " + title + " ===");
	}
}
