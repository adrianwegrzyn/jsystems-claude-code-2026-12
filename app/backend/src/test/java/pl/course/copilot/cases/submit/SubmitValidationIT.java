package pl.course.copilot.cases.submit;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

/** Synchronous validation of POST /api/cases: every message verbatim, all errors in one 400 (no model is called). */
class SubmitValidationIT extends SubmitItSupport {

	private Map<String, String> fieldErrors(JsonNode problem) {
		Map<String, String> m = new LinkedHashMap<>();
		assertThat(problem.has("fieldErrors")).as(problem.toString()).isTrue();
		problem.get("fieldErrors").properties().forEach(e -> m.put(e.getKey(), e.getValue().asString()));
		return m;
	}

	private Part jpeg() {
		return imagePart("phone-1.jpg", "image/jpeg", example("phone-1.jpg"));
	}

	private Map<String, Object> validReturn() {
		return returnOn(singleItemOrder("completed", null), "Chcę zwrócić urządzenie.");
	}

	@Test
	void everyMissingFieldIsReportedInOneResponse() {
		JsonNode problem = submitExpecting400(List.of(casePart(Map.of())));

		assertThat(problem.get("code").asString()).isEqualTo("VALIDATION_FAILED");
		assertThat(fieldErrors(problem)).containsExactlyInAnyOrderEntriesOf(Map.of(
				"type", "Wybierz typ zgłoszenia",
				"reasonCategory", "Wybierz kategorię przyczyny",
				"equipmentCategory", "Wybierz kategorię sprzętu",
				"modelName", "Podaj model urządzenia",
				"purchaseDate", "Podaj datę zakupu",
				"image", "Dodaj zdjęcie urządzenia"));
	}

	@Test
	void purchaseDateAfterTheBusinessDate() {
		Map<String, Object> form = validReturn();
		form.put("purchaseDate", businessDate().plusDays(1).toString());
		assertThat(fieldErrors(submitExpecting400(List.of(casePart(form), jpeg()))))
				.containsEntry("purchaseDate", "Data zakupu nie może być późniejsza niż " + businessDate());
	}

	@Test
	void descriptionRules() {
		Map<String, Object> complaint = complaintOn(singleItemOrder("completed", null), "krótki");
		assertThat(fieldErrors(submitExpecting400(List.of(casePart(complaint), jpeg()))))
				.containsEntry("description", "Opis jest wymagany dla reklamacji (min. 10 znaków)");

		Map<String, Object> longReturn = validReturn();
		longReturn.put("description", "x".repeat(2001));
		assertThat(fieldErrors(submitExpecting400(List.of(casePart(longReturn), jpeg()))))
				.containsEntry("description", "Opis może mieć maksymalnie 2000 znaków");
	}

	@Test
	void reasonCategoryMustBelongToTheType() {
		Map<String, Object> form = validReturn();
		form.put("reasonCategory", "BATTERY_ISSUE");
		assertThat(fieldErrors(submitExpecting400(List.of(casePart(form), jpeg()))))
				.containsEntry("reasonCategory", "Kategoria przyczyny nie pasuje do typu zgłoszenia");
	}

	@Test
	void imageErrors() {
		byte[] text = "to nie jest obraz".getBytes();
		assertThat(fieldErrors(submitExpecting400(List.of(casePart(validReturn()),
				imagePart("fake.png", "image/png", text)))))
				.containsEntry("image", "Dozwolone formaty: JPEG, PNG, WebP");

		assertThat(fieldErrors(submitExpecting400(List.of(casePart(validReturn()), jpeg(), jpeg()))))
				.containsEntry("image", "Dodaj dokładnie jedno zdjęcie");

		byte[] half = example("phone-1.jpg");
		assertThat(fieldErrors(submitExpecting400(List.of(casePart(validReturn()),
				imagePart("cut.jpg", "image/jpeg", Arrays.copyOf(half, half.length / 2))))))
				.containsEntry("image", "Nie udało się odczytać zdjęcia");

		byte[] big = new byte[10 * 1024 * 1024 + 1];
		big[0] = (byte) 0xFF;
		big[1] = (byte) 0xD8;
		big[2] = (byte) 0xFF;
		assertThat(fieldErrors(submitExpecting400(List.of(casePart(validReturn()),
				imagePart("big.jpg", "image/jpeg", big)))))
				.containsEntry("image", "Plik przekracza limit 10 MB");
	}

	@Test
	void orderNumberAndItemErrors() {
		Map<String, Object> form = validReturn();
		form.put("orderNumber", "abc");
		assertThat(fieldErrors(submitExpecting400(List.of(casePart(form), jpeg()))))
				.containsEntry("orderNumber", "Numer zamówienia musi być liczbą");

		long multi = orderWithItems(2);
		Map<String, Object> noItem = validReturn();
		noItem.put("orderNumber", String.valueOf(multi));
		noItem.remove("orderItemId");
		assertThat(fieldErrors(submitExpecting400(List.of(casePart(noItem), jpeg()))))
				.containsEntry("orderItemId", "Wybierz pozycję zamówienia");

		Map<String, Object> foreign = validReturn();
		foreign.put("orderNumber", String.valueOf(multi));
		foreign.put("orderItemId", itemOfOtherOrder(multi));
		assertThat(fieldErrors(submitExpecting400(List.of(casePart(foreign), jpeg()))))
				.containsEntry("orderItemId", "Wybierz pozycję zamówienia");
	}

	@Test
	void formImageAndOrderErrorsAreMergedIntoOneResponse() {
		Map<String, Object> form = new LinkedHashMap<>();
		form.put("orderNumber", "12x");
		JsonNode problem = submitExpecting400(List.of(casePart(form), imagePart("fake.png", "image/png", "abc".getBytes())));
		assertThat(fieldErrors(problem)).containsEntry("type", "Wybierz typ zgłoszenia")
				.containsEntry("orderNumber", "Numer zamówienia musi być liczbą")
				.containsEntry("modelName", "Podaj model urządzenia")
				.containsEntry("image", "Dozwolone formaty: JPEG, PNG, WebP");
	}

	/** TAC-001-04: laptop-1.png is accepted as JPEG; the stored copy is at most 1568 px and 600 KB. */
	@Test
	void laptopPngIsAcceptedAndStoredReduced() throws Exception {
		Map<String, Object> form = validReturn();
		SseEvent first = readUntilThenClose(
				submitRequest(List.of(casePart(form), imagePart("laptop-1.png", "image/png", example("laptop-1.png")))),
				"case");
		long caseId = first.tree(json).get("caseId").asLong();

		Plain image = sendPlain(java.net.http.HttpRequest.newBuilder(
				java.net.URI.create(baseUrl() + "/api/cases/" + caseId + "/image")).GET().build());
		assertThat(image.status()).isEqualTo(200);
		byte[] stored = jdbc.sql("SELECT jpeg FROM case_images WHERE case_id = :id").param("id", caseId)
				.query(byte[].class).single();
		assertThat(stored.length).isLessThanOrEqualTo(600 * 1024);
		assertThat(stored[0]).isEqualTo((byte) 0xFF);
		BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(stored));
		assertThat(Math.max(decoded.getWidth(), decoded.getHeight())).isLessThanOrEqualTo(1568);
		assertThat(jdbc.sql("SELECT original_format FROM case_images WHERE case_id = :id").param("id", caseId)
				.query(String.class).single()).isEqualTo("JPEG");
		// let the pipeline of this case finish so that no model call is still running when the next test starts
		awaitNotProcessing(caseId, Duration.ofMinutes(3));
	}
}
