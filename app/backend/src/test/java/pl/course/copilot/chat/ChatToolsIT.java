package pl.course.copilot.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/** TAC-002-06 on real rows: every tool is scoped to the case; no identifier can be passed in. */
class ChatToolsIT extends ChatItSupport {

	private record Hist(String product, String type) {
	}

	@Test
	void historyHoldsOnlyTheCaseCustomersEntries() {
		long caseId = chatCase();
		long customerId = customerOfCase(caseId);
		ChatTools.CaseScope scope = new ChatTools.CaseScope(caseId, orderOfCase(caseId));

		// the same entries by a direct query, written independently of SampleDataRepository
		List<Hist> historical = jdbc.sql("""
				SELECT p.name, c.type FROM complaints c JOIN orders o ON o.id = c.order_id
				JOIN products p ON p.id = c.product_id WHERE o.customer_id = :cid""")
				.param("cid", customerId).query((rs, n) -> new Hist(rs.getString(1), rs.getString(2))).list();
		List<Hist> appCases = jdbc.sql("""
				SELECT p.name, k.case_type FROM cases k LEFT JOIN products p ON p.id = k.product_id
				WHERE k.customer_id = :cid AND k.id <> :self""")
				.param("cid", customerId).param("self", caseId)
				.query((rs, n) -> new Hist(rs.getString(1), rs.getString(2))).list();
		assertThat(historical).hasSizeGreaterThanOrEqualTo(2);

		String result = chatTools.execute(scope, "get_customer_history", "{}");
		System.out.println("CHAT-TOOLS-IT history result:\n" + result);
		List<String> lines = result.lines().filter(l -> l.startsWith("- ")).toList();
		assertThat(lines).hasSize(historical.size() + appCases.size());
		for (Hist h : historical) {
			assertThat(result).contains(h.product());
		}

		// products that only other customers complained about never appear
		List<String> foreignProducts = jdbc.sql("""
				SELECT DISTINCT p.name FROM complaints c JOIN orders o ON o.id = c.order_id
				JOIN products p ON p.id = c.product_id WHERE o.customer_id <> :cid
				AND p.name NOT IN (SELECT p2.name FROM complaints c2 JOIN orders o2 ON o2.id = c2.order_id
				                   JOIN products p2 ON p2.id = c2.product_id WHERE o2.customer_id = :cid)""")
				.param("cid", customerId).query(String.class).list();
		for (String product : foreignProducts) {
			assertThat(result).doesNotContain(product);
		}
	}

	@Test
	void anIdentifierInTheArgumentsChangesNothing() {
		long caseId = chatCase();
		long orderId = orderOfCase(caseId);
		long otherOrder = jdbc.sql("""
				SELECT o2.id FROM orders o2 WHERE o2.customer_id <> (SELECT customer_id FROM orders WHERE id = :o)
				ORDER BY o2.id LIMIT 1""").param("o", orderId).query(Long.class).single();
		ChatTools.CaseScope scope = new ChatTools.CaseScope(caseId, orderId);

		String plain = chatTools.execute(scope, "get_customer_history", "{}");
		assertThat(chatTools.execute(scope, "get_customer_history",
				"{\"customer_id\": 1, \"customerId\": 1, \"order_id\": " + otherOrder + "}")).isEqualTo(plain);
		String order = chatTools.execute(scope, "get_case_order", "{}");
		assertThat(chatTools.execute(scope, "get_case_order", "{\"order_id\": " + otherOrder + "}")).isEqualTo(order);
	}

	@Test
	void caseOrderListsTheOrderItemsStatusAndDate() {
		long caseId = chatCase();
		long orderId = orderOfCase(caseId);
		String result = chatTools.execute(new ChatTools.CaseScope(caseId, orderId), "get_case_order", "{}");
		System.out.println("CHAT-TOOLS-IT order result:\n" + result);
		String productName = jdbc.sql("""
				SELECT p.name FROM order_items i JOIN products p ON p.id = i.product_id WHERE i.order_id = :o""")
				.param("o", orderId).query(String.class).single();
		String status = jdbc.sql("SELECT status FROM orders WHERE id = :o").param("o", orderId).query(String.class)
				.single();
		String date = jdbc.sql("SELECT order_date FROM orders WHERE id = :o").param("o", orderId).query(String.class)
				.single();
		assertThat(result).contains(String.valueOf(orderId), productName, status, date);
	}

	@Test
	void aCaseWithoutAnOrderGetsNoOrderAndNoHistory() {
		ChatTools.CaseScope none = new ChatTools.CaseScope(chatCase(), null);
		assertThat(chatTools.execute(none, "get_case_order", "{}")).containsIgnoringCase("brak zamówienia");
		assertThat(chatTools.execute(none, "get_customer_history", "{}")).containsIgnoringCase("brak");
	}

	@Test
	void searchReturnsAtMostThreeSectionsWithFileNames() {
		String result = chatTools.execute(new ChatTools.CaseScope(chatCase(), null), "search_product_cards",
				"{\"query\":\"gwarancja i zwrot\"}");
		System.out.println("CHAT-TOOLS-IT search result:\n" + result);
		assertThat(result).contains(".md");
		assertThat(result.lines().filter(l -> l.startsWith("[")).count()).isBetween(1L, 3L);
		assertThat(result.length()).isLessThanOrEqualTo(4000);
	}
}
