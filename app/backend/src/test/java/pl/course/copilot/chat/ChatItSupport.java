package pl.course.copilot.chat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.function.Consumer;

import org.springframework.beans.factory.annotation.Autowired;

import pl.course.copilot.cases.persistence.ChatMessage;
import pl.course.copilot.cases.submit.SubmitItSupport;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Base of the chat ITs: the full application (real OpenRouter and Jev beans, nothing mocked) and a case built by the
 * real T15 submission. The case is created once per JVM, because each submission costs real model calls.
 */
public abstract class ChatItSupport extends SubmitItSupport {

	static final String OFF_TOPIC = "Mogę pomóc tylko w sprawach zwrotów i reklamacji tej sprawy.";
	static final String ERROR_TEXT = "Nie udało się uzyskać odpowiedzi";

	/**
	 * The order picked for the chat cases: a completed order with exactly one item, whose customer has at least two
	 * entries in the history (complaints of the sample data). The SQL is recorded in the T16 handoff.
	 */
	static final String ORDER_WITH_HISTORY_SQL = """
			SELECT o.id, i.id, p.name, p.category, o.order_date, o.status
			FROM orders o JOIN order_items i ON i.order_id = o.id JOIN products p ON p.id = i.product_id
			WHERE o.status = 'completed'
			  AND (SELECT count(*) FROM order_items x WHERE x.order_id = o.id) = 1
			  AND (SELECT count(*) FROM complaints c JOIN orders o2 ON o2.id = c.order_id
			       WHERE o2.customer_id = o.customer_id) >= 2
			ORDER BY o.id LIMIT 1""";

	private static volatile Long sharedCaseId;

	private static final JsonMapper MAPPER = JsonMapper.builder().build();

	@Autowired
	protected ChatTools chatTools;

	/** One chat event with the time since the request was sent. */
	public record ChatEvent(String name, String data, long atMs) {
		JsonNode tree(JsonMapper mapper) {
			return mapper.readTree(data);
		}
	}

	/** A finished chat exchange. */
	public record ChatRun(int status, List<ChatEvent> events, long elapsedMs) {
		List<String> names() {
			return events.stream().map(ChatEvent::name).toList();
		}

		List<ChatEvent> named(String name) {
			return events.stream().filter(e -> e.name().equals(name)).toList();
		}

		ChatEvent first(String name) {
			return named(name).stream().findFirst().orElse(null);
		}
	}

	protected OrderRow orderWithHistory() {
		return jdbc.sql(ORDER_WITH_HISTORY_SQL)
				.query((rs, n) -> new OrderRow(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4),
						rs.getString(5), rs.getString(6)))
				.single();
	}

	/** The shared case: the real submission (IMAGE, RULES, JEV, AGENT) of a complaint on {@link #orderWithHistory()}. */
	protected synchronized long chatCase() {
		if (sharedCaseId == null) {
			OrderRow order = orderWithHistory();
			Stream s = readAll(submitRequest(List.of(
					casePart(complaintOn(order, "Telefon bardzo szybko traci ładunek baterii i wyłącza się.")),
					imagePart("phone-1.jpg", "image/jpeg", example("phone-1.jpg")))));
			long id = s.events().get(0).tree(json).get("caseId").asLong();
			String status = awaitNotProcessing(id, Duration.ofSeconds(120));
			if (!"AWAITING_DECISION".equals(status)) {
				throw new IllegalStateException("The chat test case ended " + status + ": " + runs(id));
			}
			sharedCaseId = id;
			System.out.println("CHAT-IT case " + id + " built on order " + order.orderId());
		}
		return sharedCaseId;
	}

	protected long customerOfCase(long caseId) {
		return jdbc.sql("SELECT customer_id FROM cases WHERE id = :id").param("id", caseId).query(Long.class).single();
	}

	protected long orderOfCase(long caseId) {
		return jdbc.sql("SELECT order_id FROM cases WHERE id = :id").param("id", caseId).query(Long.class).single();
	}

	// ---- HTTP ----

	protected HttpRequest chatRequest(long caseId, String jsonBody) {
		return HttpRequest.newBuilder(URI.create(baseUrl() + "/api/cases/" + caseId + "/messages"))
				.header("Content-Type", "application/json").header("Accept", "text/event-stream")
				.timeout(Duration.ofMinutes(3)).POST(HttpRequest.BodyPublishers.ofString(jsonBody)).build();
	}

	protected HttpRequest chatRequestFor(long caseId, String content) {
		return chatRequest(caseId, json.writeValueAsString(Map.of("content", content)));
	}

	/** Reads the stream to its end, timestamping every event. {@code listener} sees each event as it arrives. */
	protected ChatRun readChat(HttpRequest request, Consumer<ChatEvent> listener) {
		long start = System.nanoTime();
		try {
			HttpResponse<InputStream> r = HttpClient.newHttpClient().send(request,
					HttpResponse.BodyHandlers.ofInputStream());
			List<ChatEvent> events = new ArrayList<>();
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(r.body(), StandardCharsets.UTF_8))) {
				String name = null;
				StringBuilder data = new StringBuilder();
				String line;
				while ((line = reader.readLine()) != null) {
					if (line.isEmpty()) {
						if (name != null || data.length() > 0) {
							ChatEvent e = new ChatEvent(name, data.toString(), (System.nanoTime() - start) / 1_000_000);
							events.add(e);
							if (listener != null) {
								listener.accept(e);
							}
						}
						name = null;
						data.setLength(0);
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
			}
			return new ChatRun(r.statusCode(), events, (System.nanoTime() - start) / 1_000_000);
		}
		catch (IOException e) {
			throw new IllegalStateException(e);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

	protected ChatRun chat(long caseId, String content) {
		return readChat(chatRequestFor(caseId, content), null);
	}

	/** A reply that runs in the background; {@code firstEvent} opens when its first event has arrived. */
	public record Running(CompletableFuture<ChatRun> result, CountDownLatch firstEvent) {
	}

	protected Running startChat(long caseId, String content) {
		CountDownLatch first = new CountDownLatch(1);
		CompletableFuture<ChatRun> f = CompletableFuture.supplyAsync(
				() -> readChat(chatRequestFor(caseId, content), e -> first.countDown()));
		return new Running(f, first);
	}

	/** Reads until the first event with this name, then closes the connection: a client that goes away. */
	protected ChatEvent readChatUntilThenClose(HttpRequest request, String eventName) {
		SseEvent e = readUntilThenClose(request, eventName);
		return new ChatEvent(e.name(), e.data(), 0);
	}

	// ---- database ----

	protected List<ChatMessage> savedMessages(long caseId) {
		return messages.list(caseId);
	}

	protected static String joinedDeltas(ChatRun run) {
		StringBuilder sb = new StringBuilder();
		for (ChatEvent e : run.named("delta")) {
			sb.append(MAPPER.readTree(e.data()).get("text").asString());
		}
		return sb.toString();
	}

	protected static void print(String title, ChatRun run) {
		System.out.println("=== SSE " + title + " | HTTP " + run.status() + " | " + run.elapsedMs() + " ms ===");
		for (ChatEvent e : run.events()) {
			System.out.println("[+" + e.atMs() + " ms] event: " + e.name() + "\ndata: " + e.data() + "\n");
		}
		System.out.println("=== END SSE " + title + " ===");
	}
}
