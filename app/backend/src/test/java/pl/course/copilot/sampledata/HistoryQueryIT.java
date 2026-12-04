package pl.course.copilot.sampledata;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Comparator;
import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.cases.persistence.CaseItSupport;
import pl.course.copilot.common.CaseStatus;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.DecisionSource;
import pl.course.copilot.common.NextStep;
import tools.jackson.databind.JsonNode;

class HistoryQueryIT extends CaseItSupport {

	private long customerWithMostComplaints() {
		return writeJdbc.sql("""
				SELECT o.customer_id FROM complaints c JOIN orders o ON o.id = c.order_id
				GROUP BY o.customer_id ORDER BY count(*) DESC, o.customer_id LIMIT 1""").query(Long.class).single();
	}

	private long complaintCount(long customerId) {
		return writeJdbc
				.sql("SELECT count(*) FROM complaints c JOIN orders o ON o.id = c.order_id WHERE o.customer_id = :c")
				.param("c", customerId).query(Long.class).single();
	}

	private long orderOf(long customerId) {
		return writeJdbc.sql("SELECT min(id) FROM orders WHERE customer_id = :c").param("c", customerId)
				.query(Long.class).single();
	}

	@Test
	void newestFiveAndRemainingCountThenAppCasesFirst() {
		// the sample data has at most 4 complaints per customer, so more than 5 entries need app cases
		long customer = customerWithMostComplaints();
		long historical = complaintCount(customer);
		assertThat(historical).isBetween(2L, 5L);
		long order = orderOf(customer);

		JsonNode before = tree(get("/api/orders/" + order)).get("history");
		assertThat(before.get("entries")).hasSize((int) historical);
		assertThat(before.get("remainingCount").asInt()).isZero();
		JsonNode first = before.get("entries").get(0);
		assertThat(first.get("source").asString()).isEqualTo("HISTORICAL");
		assertThat(first.get("type").asString()).isIn("COMPLAINT", "RETURN");
		assertThat(first.get("decision").asString()).isIn("ACCEPTED", "REJECTED", "PARTIAL_REFUND");

		// three application cases, all newer than the sample data
		long[] ids = new long[3];
		for (int i = 0; i < 3; i++) {
			at("2099-01-0" + (i + 1) + "T10:00:00.123Z");
			ids[i] = cases.insert(verifiedCase(order), image());
		}
		cases.saveProposal(ids[2], proposal(Decision.ACCEPTED, NextStep.READY));
		cases.setStatus(ids[2], CaseStatus.AWAITING_DECISION, null);

		long total = historical + 3;
		JsonNode after = tree(get("/api/orders/" + order)).get("history");
		assertThat(after.get("entries")).hasSize(5);
		assertThat(after.get("remainingCount").asLong()).isEqualTo(total - 5);
		List<String> dates = after.get("entries").valueStream().map(e -> e.get("date").asString()).toList();
		assertThat(dates).isSortedAccordingTo(Comparator.reverseOrder());
		assertThat(dates.subList(0, 3)).containsExactly("2099-01-03", "2099-01-02", "2099-01-01");
		JsonNode app = after.get("entries").get(0);
		assertThat(app.get("source").asString()).isEqualTo("APP_CASE");
		assertThat(app.get("type").asString()).isEqualTo("RETURN");
		assertThat(app.get("decision").asString()).isEqualTo("ACCEPTED");
		assertThat(after.get("entries").get(1).get("decision").isNull()).isTrue();
		assertThat(after.get("entries").get(3).get("source").asString()).isEqualTo("HISTORICAL");

		// the final decision wins over the proposal
		cases.saveFinalDecision(ids[2], Decision.REJECTED, DecisionSource.HUMAN, "Powod", true);
		JsonNode decided = tree(get("/api/orders/" + order)).get("history").get("entries").get(0);
		assertThat(decided.get("decision").asString()).isEqualTo("REJECTED");
	}

	@Test
	void customerWithNoHistoryHasEmptyList() {
		long order = writeJdbc.sql("""
				SELECT min(o.id) FROM orders o WHERE o.customer_id NOT IN
				  (SELECT o2.customer_id FROM complaints c JOIN orders o2 ON o2.id = c.order_id)
				  AND o.customer_id NOT IN (SELECT customer_id FROM cases WHERE customer_id IS NOT NULL)""")
				.query(Long.class).single();
		JsonNode history = tree(get("/api/orders/" + order)).get("history");
		assertThat(history.get("entries")).isEmpty();
		assertThat(history.get("remainingCount").asInt()).isZero();
	}
}
