package pl.course.copilot.cases.persistence;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import pl.course.copilot.common.CaseStatus;
import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.ImageFormat;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.OrderVerification;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.Stage;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Shared base: real temp SQLite built by the migrations, real HTTP server on a random port. */
@SpringBootTest(classes = CaseTestConfig.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
public abstract class CaseItSupport {

	@TempDir
	static Path tmp;

	@DynamicPropertySource
	static void props(DynamicPropertyRegistry registry) {
		registry.add("app.db.path", () -> tmp.resolve("case-it.db").toString());
	}

	@LocalServerPort
	protected int port;

	@Autowired
	protected JdbcClient writeJdbc;

	@Autowired
	protected JsonMapper json;

	@Autowired
	protected CaseRepository cases;

	@Autowired
	protected CaseTestConfig.MutableClock clock;

	public record Http(int status, byte[] body, java.net.http.HttpHeaders headers) {
		public String text() {
			return new String(body, StandardCharsets.UTF_8);
		}
	}

	protected Http get(String path) {
		return send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build());
	}

	protected Http post(String path, String jsonBody) {
		return send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString(jsonBody)).build());
	}

	private Http send(HttpRequest request) {
		try {
			HttpResponse<byte[]> r = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofByteArray());
			return new Http(r.statusCode(), r.body(), r.headers());
		} catch (IOException e) {
			throw new IllegalStateException(e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

	protected JsonNode tree(Http response) {
		return json.readTree(response.text());
	}

	/** Order id with exactly n items, found on the migrated data. */
	protected long orderWithItems(int n) {
		return writeJdbc
				.sql("SELECT order_id FROM order_items GROUP BY order_id HAVING count(*) = :n ORDER BY order_id LIMIT 1")
				.param("n", n).query(Long.class).single();
	}

	protected long orderWithStatus(String status) {
		return writeJdbc.sql("SELECT id FROM orders WHERE status = :s ORDER BY id LIMIT 1")
				.param("s", status).query(Long.class).single();
	}

	protected long customerOf(long orderId) {
		return writeJdbc.sql("SELECT customer_id FROM orders WHERE id = :o").param("o", orderId)
				.query(Long.class).single();
	}

	protected long firstItemOf(long orderId) {
		return writeJdbc.sql("SELECT min(id) FROM order_items WHERE order_id = :o").param("o", orderId)
				.query(Long.class).single();
	}

	protected long productOfItem(long itemId) {
		return writeJdbc.sql("SELECT product_id FROM order_items WHERE id = :i").param("i", itemId)
				.query(Long.class).single();
	}

	protected NewCase verifiedCase(long orderId) {
		long item = firstItemOf(orderId);
		return new NewCase(CaseType.RETURN, ReasonCategory.CHANGED_MIND,
				Map.of("orderNumber", String.valueOf(orderId), "description", "Opis"),
				OrderVerification.VERIFIED, String.valueOf(orderId), orderId, item, customerOf(orderId),
				productOfItem(item), List.of(), "2026-06-01", "2026-07-01");
	}

	protected NewCaseImage image() {
		return new NewCaseImage(new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01, 0x02, 0x03 }, 640, 480,
				ImageFormat.PNG, 12345L);
	}

	protected static Proposal proposal(Decision decision, NextStep next) {
		return new Proposal(decision, next, "STEP1_TEST", "Powod testowy", false, List.of(), List.of(), false, false,
				false);
	}

	/** Inserts a verified case and brings it to the given state; proposed may be null (no proposal). */
	protected long caseIn(CaseStatus status, NextStep next, Decision proposed) {
		long id = cases.insert(verifiedCase(orderWithItems(1)), image());
		if (proposed != null) {
			cases.saveStageOutput(id, Stage.RULES, new StageOutput.RulesOutput(List.of(), proposal(proposed, next)));
		} else {
			cases.setNextStep(id, next);
		}
		cases.setStatus(id, status, status == CaseStatus.FAILED ? Stage.JEV : null);
		return id;
	}

	protected void at(String isoInstant) {
		clock.set(Instant.parse(isoInstant));
	}
}
