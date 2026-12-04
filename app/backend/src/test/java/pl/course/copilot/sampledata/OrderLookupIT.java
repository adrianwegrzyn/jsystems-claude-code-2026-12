package pl.course.copilot.sampledata;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Test;

import pl.course.copilot.cases.persistence.CaseItSupport;
import pl.course.copilot.common.EquipmentCategory;
import tools.jackson.databind.JsonNode;

class OrderLookupIT extends CaseItSupport {

	@Test
	void ordersWithOneTwoAndThreeItems() {
		for (int n = 1; n <= 3; n++) {
			long id = orderWithItems(n);
			long start = System.nanoTime();
			Http r = get("/api/orders/" + id);
			long ms = (System.nanoTime() - start) / 1_000_000;
			assertThat(r.status()).isEqualTo(200);
			assertThat(ms).as("TAC-001-07 lookup time").isLessThanOrEqualTo(2000);
			JsonNode body = tree(r);
			assertThat(body.get("orderNumber").asLong()).isEqualTo(id);
			assertThat(body.get("items")).hasSize(n);
			assertThat(body.get("customerCountry").asString()).isNotBlank();
			assertThat(body.get("orderDate").asString()).matches("\\d{4}-\\d{2}-\\d{2}");
			assertThat(body.get("status").asString()).isIn("completed", "cancelled", "pending");
			assertThat(body.has("customerName")).isFalse();
			assertThat(body.has("customerId")).isFalse();
			Set<String> codes = Set.of("LAPTOP", "MONITOR", "ROUTER", "SMARTPHONE", "SMARTWATCH", "TABLET", "HEADPHONES");
			for (JsonNode item : body.get("items")) {
				assertThat(item.get("itemId").asLong()).isPositive();
				assertThat(item.get("productId").asLong()).isPositive();
				assertThat(item.get("productName").asString()).isNotBlank();
				assertThat(codes).contains(item.get("equipmentCategory").asString());
				EquipmentCategory.valueOf(item.get("equipmentCategory").asString());
				assertThat(item.get("unitPrice").asDouble()).isPositive();
			}
			assertThat(body.get("history").get("entries").size()).isLessThanOrEqualTo(5);
			assertThat(body.get("history").get("remainingCount").asInt()).isGreaterThanOrEqualTo(0);
			if (n == 2) {
				System.out.println("T14 OrderLookupResponse: " + r.text());
			}
		}
	}

	@Test
	void unknownOrderIsNotFoundWithExactText() {
		Http r = get("/api/orders/99999999");
		assertThat(r.status()).isEqualTo(404);
		JsonNode body = tree(r);
		assertThat(body.get("detail").asString()).isEqualTo("Nie znaleziono zamówienia o numerze 99999999");
		assertThat(body.get("code").asString()).isEqualTo("NOT_FOUND");
	}

	@Test
	void notAPositiveIntegerIsBadRequest() {
		for (String bad : new String[] { "abc", "0", "-5", "1.5", "99999999999999999999" }) {
			Http r = get("/api/orders/" + bad);
			assertThat(r.status()).as(bad).isEqualTo(400);
			assertThat(tree(r).get("detail").asString()).as(bad).isEqualTo("Numer zamówienia musi być liczbą");
		}
	}

	@Test
	void cancelledAndPendingOrdersAreReturnedWithTheirStatus() {
		for (String status : new String[] { "cancelled", "pending", "completed" }) {
			long id = orderWithStatus(status);
			Http r = get("/api/orders/" + id);
			assertThat(r.status()).isEqualTo(200);
			assertThat(tree(r).get("status").asString()).isEqualTo(status);
		}
	}

	@Test
	void everySampledOrderRespondsWithinTwoSeconds() {
		var ids = writeJdbc.sql("SELECT id FROM orders ORDER BY id % 97, id LIMIT 60").query(Long.class).list();
		long worst = 0;
		for (long id : ids) {
			long start = System.nanoTime();
			Http r = get("/api/orders/" + id);
			worst = Math.max(worst, (System.nanoTime() - start) / 1_000_000);
			assertThat(r.status()).isEqualTo(200);
		}
		assertThat(worst).isLessThanOrEqualTo(2000);
	}
}
