package pl.course.copilot.eval;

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
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * HTTP side of the evaluation: {@code POST /api/cases} (multipart, then an SSE stream read to its end with the JDK
 * HttpClient) and {@code GET /api/cases/{id}}. Same approach as the existing integration tests.
 */
final class EvalClient {

	/** Outcome of one submission. {@code terminal} is "done", "error" or null (stream ended without either). */
	record Submission(int httpStatus, Long caseId, String terminal, String terminalData, long elapsedMs, String problem) {
	}

	private final HttpClient http = HttpClient.newHttpClient();
	private final JsonMapper json;
	private final String baseUrl;

	EvalClient(JsonMapper json, int port) {
		this.json = json;
		this.baseUrl = "http://localhost:" + port;
	}

	Submission submit(Object form, String imageName, byte[] image) {
		long start = System.nanoTime();
		String boundary = "----eval" + UUID.randomUUID().toString().replace("-", "");
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		part(out, boundary, "case", null, "application/json", json.writeValueAsString(form).getBytes(StandardCharsets.UTF_8));
		part(out, boundary, "image", imageName, contentType(imageName), image);
		out.writeBytes(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
		HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/api/cases"))
				.header("Content-Type", "multipart/form-data; boundary=" + boundary).header("Accept", "text/event-stream")
				.timeout(Duration.ofMinutes(5)).POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build();
		try {
			HttpResponse<InputStream> r = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(r.body(), StandardCharsets.UTF_8))) {
				if (r.statusCode() != 200) {
					return new Submission(r.statusCode(), null, null, null, elapsed(start),
							"HTTP " + r.statusCode() + " " + abbreviate(reader.lines().reduce("", String::concat)));
				}
				Long caseId = null;
				String terminal = null;
				String terminalData = null;
				String name = null;
				StringBuilder data = new StringBuilder();
				List<String> seen = new ArrayList<>();
				String line;
				while ((line = reader.readLine()) != null) {
					if (line.isEmpty()) {
						if (name != null) {
							seen.add(name);
							if ("case".equals(name)) {
								caseId = json.readTree(data.toString()).get("caseId").asLong();
							}
							else if ("done".equals(name) || "error".equals(name)) {
								terminal = name;
								terminalData = data.toString();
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
				return new Submission(200, caseId, terminal, terminalData, elapsed(start),
						terminal == null ? "stream ended without done or error after events " + seen : null);
			}
		}
		catch (IOException e) {
			return new Submission(0, null, null, null, elapsed(start), "I/O error: " + e);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return new Submission(0, null, null, null, elapsed(start), "interrupted");
		}
	}

	JsonNode view(long caseId) {
		HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/api/cases/" + caseId))
				.timeout(Duration.ofSeconds(30)).GET().build();
		try {
			HttpResponse<String> r = http.send(request, HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() != 200) {
				throw new IllegalStateException("GET /api/cases/" + caseId + " answered " + r.statusCode());
			}
			return json.readTree(r.body());
		}
		catch (IOException e) {
			throw new IllegalStateException(e);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

	private static void part(ByteArrayOutputStream out, String boundary, String name, String filename, String type,
			byte[] content) {
		StringBuilder head = new StringBuilder("--").append(boundary).append("\r\n");
		head.append("Content-Disposition: form-data; name=\"").append(name).append('"');
		if (filename != null) {
			head.append("; filename=\"").append(filename).append('"');
		}
		head.append("\r\nContent-Type: ").append(type).append("\r\n\r\n");
		out.writeBytes(head.toString().getBytes(StandardCharsets.UTF_8));
		out.writeBytes(content);
		out.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
	}

	private static String contentType(String file) {
		String f = file.toLowerCase(java.util.Locale.ROOT);
		if (f.endsWith(".png")) {
			return "image/png";
		}
		if (f.endsWith(".webp")) {
			return "image/webp";
		}
		return "image/jpeg";
	}

	private static long elapsed(long startNanos) {
		return (System.nanoTime() - startNanos) / 1_000_000;
	}

	private static String abbreviate(String s) {
		return s.length() <= 300 ? s : s.substring(0, 300) + "...";
	}
}
