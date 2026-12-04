package pl.course.copilot.sampledata;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import pl.course.copilot.persistence.PersistenceITConfig;

@SpringBootTest(classes = PersistenceITConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SampleDataRepositoryIT {

	@TempDir
	static Path tmp;

	@DynamicPropertySource
	static void props(DynamicPropertyRegistry registry) {
		registry.add("app.db.path", () -> tmp.resolve("sample.db").toString());
	}

	@Autowired
	SampleDataRepository repository;

	@Autowired
	JdbcClient writeJdbc;

	/**
	 * Order id with exactly N items, found with this read-only query on the migrated data (identical
	 * to the CSV): {@code SELECT order_id FROM order_items GROUP BY order_id HAVING count(*) = N
	 * ORDER BY order_id LIMIT 1}.
	 */
	private long orderWithItems(int n) {
		return writeJdbc
				.sql("SELECT order_id FROM order_items GROUP BY order_id HAVING count(*) = :n ORDER BY order_id LIMIT 1")
				.param("n", n).query(Long.class).single();
	}

	@Test
	void findOrderReturnsOneTwoAndThreeItems() {
		for (int n = 1; n <= 3; n++) {
			long id = orderWithItems(n);
			OrderView order = repository.findOrder(id).orElseThrow();
			assertThat(order.id()).isEqualTo(id);
			assertThat(order.items()).hasSize(n);
			assertThat(order.customerCountry()).isNotBlank();
			assertThat(order.items()).allSatisfy(item -> {
				assertThat(item.productName()).isNotBlank();
				assertThat(item.category()).isNotBlank();
			});
		}
	}

	@Test
	void findOrderUnknownIdIsEmpty() {
		assertThat(repository.findOrder(99_999_999L)).isEmpty();
	}

	@Test
	void findProductByNameAndListProducts() {
		assertThat(repository.listProducts()).hasSize(60);
		Product p = repository.findProductByName("Nexon X15").orElseThrow();
		assertThat(p.category()).isEqualTo("laptop");
		assertThat(repository.findProductByName("No such product")).isEmpty();
	}

	@Test
	void customerHistoryIsNewestFirstAndIncludesAppCases() {
		// customer with the most historical complaints (query on the migrated data)
		long customerId = writeJdbc.sql("""
				SELECT o.customer_id FROM complaints c JOIN orders o ON o.id = c.order_id
				GROUP BY o.customer_id ORDER BY count(*) DESC, o.customer_id LIMIT 1""").query(Long.class).single();
		long historical = writeJdbc
				.sql("SELECT count(*) FROM complaints c JOIN orders o ON o.id = c.order_id WHERE o.customer_id = :c")
				.param("c", customerId).query(Long.class).single();

		writeJdbc.sql("""
				INSERT INTO cases(status, case_type, reason_category, form_json, order_verification, customer_id, product_id,
				                  differences_json, purchase_date_effective, business_date, proposed_decision, created_at, updated_at)
				VALUES ('AWAITING_DECISION', 'RETURN', 'CHANGED_MIND', '{}', 'VERIFIED', :c, 1,
				        '[]', '2026-06-01', '2026-07-01', 'ACCEPT', '2099-01-02T10:00:00.000Z', '2099-01-02T10:00:00.000Z')""")
				.param("c", customerId).update();

		List<HistoryEntry> history = repository.findCustomerHistory(customerId);

		assertThat(history).hasSize((int) historical + 1);
		assertThat(history.get(0).source()).isEqualTo("APP_CASE");
		assertThat(history.get(0).date()).isEqualTo("2099-01-02");
		assertThat(history.get(0).productName()).isEqualTo("Nexon X15");
		assertThat(history.get(0).decision()).isEqualTo("ACCEPT");
		assertThat(history).extracting(HistoryEntry::date).isSortedAccordingTo(Comparator.reverseOrder());
		assertThat(history.stream().skip(1)).allSatisfy(e -> assertThat(e.source()).isEqualTo("HISTORICAL"));
	}

	@Test
	void historyExcludesTheGivenCaseById() {
		long customerId = writeJdbc.sql("SELECT customer_id FROM orders ORDER BY id DESC LIMIT 1").query(Long.class)
				.single();
		String insert = """
				INSERT INTO cases(status, case_type, reason_category, form_json, order_verification, customer_id, product_id,
				                  differences_json, purchase_date_effective, business_date, proposed_decision, created_at, updated_at)
				VALUES ('AWAITING_DECISION', 'COMPLAINT', 'BATTERY_ISSUE', '{}', 'VERIFIED', :c, 1,
				        '[]', '2026-06-01', '2026-07-01', :d, '2099-03-04T10:00:00.000Z', '2099-03-04T10:00:00.000Z')""";
		writeJdbc.sql(insert).param("c", customerId).param("d", "ACCEPTED").update();
		writeJdbc.sql(insert).param("c", customerId).param("d", "REJECTED").update();
		long excluded = writeJdbc.sql("SELECT max(id) FROM cases WHERE customer_id = :c").param("c", customerId)
				.query(Long.class).single();
		int all = repository.findCustomerHistory(customerId).size();

		List<HistoryEntry> history = repository.findCustomerHistory(customerId, excluded);

		assertThat(history).hasSize(all - 1);
		assertThat(history).filteredOn(e -> e.date().equals("2099-03-04")).extracting(HistoryEntry::decision)
				.containsExactly("ACCEPTED");
		assertThat(repository.findCustomerHistory(customerId, null)).hasSize(all);
	}

	@Test
	void customerWithoutHistoryIsEmpty() {
		assertThat(repository.findCustomerHistory(99_999_999L)).isEmpty();
	}
}
