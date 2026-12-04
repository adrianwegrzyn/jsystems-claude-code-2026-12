package pl.course.copilot.sampledata;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import pl.course.copilot.persistence.AppRead;

/** Read-only access to the sample tables and to the customer history (ADR-004 section 5). */
@Repository
public class SampleDataRepository {

	private final JdbcClient jdbc;

	public SampleDataRepository(@AppRead JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public Optional<OrderView> findOrder(long id) {
		record Head(long id, long customerId, String country, String orderDate, String status) {
		}
		Optional<Head> head = jdbc.sql("""
				SELECT o.id, o.customer_id, c.country, o.order_date, o.status
				FROM orders o JOIN customers c ON c.id = o.customer_id WHERE o.id = :id""")
				.param("id", id)
				.query((rs, n) -> new Head(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4), rs.getString(5)))
				.optional();
		return head.map(h -> {
			List<OrderItemView> items = jdbc.sql("""
					SELECT i.id, i.product_id, p.name, p.category, i.quantity, i.unit_price
					FROM order_items i JOIN products p ON p.id = i.product_id
					WHERE i.order_id = :id ORDER BY i.id""")
					.param("id", id)
					.query((rs, n) -> new OrderItemView(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4),
							rs.getInt(5), rs.getDouble(6)))
					.list();
			return new OrderView(h.id(), h.customerId(), h.country(), h.orderDate(), h.status(), items);
		});
	}

	/**
	 * Historical complaints (source HISTORICAL; type and decision as stored, lower case) plus application
	 * cases (source APP_CASE; codes as stored, upper case), newest first.
	 */
	public List<HistoryEntry> findCustomerHistory(long customerId) {
		return findCustomerHistory(customerId, null);
	}

	/** As {@link #findCustomerHistory(long)}, without the application case {@code excludeCaseId} (the case itself). */
	public List<HistoryEntry> findCustomerHistory(long customerId, Long excludeCaseId) {
		return jdbc.sql("""
				SELECT date, product_name, type, decision, source FROM (
				  SELECT c.created_at AS date, p.name AS product_name, c.type AS type, c.decision AS decision,
				         'HISTORICAL' AS source, c.id AS sort_id
				  FROM complaints c
				  JOIN orders o ON o.id = c.order_id
				  JOIN products p ON p.id = c.product_id
				  WHERE o.customer_id = :cid
				  UNION ALL
				  SELECT substr(k.created_at, 1, 10), p.name, k.case_type, COALESCE(k.final_decision, k.proposed_decision),
				         'APP_CASE', k.id
				  FROM cases k
				  LEFT JOIN products p ON p.id = k.product_id
				  WHERE k.customer_id = :cid AND k.id <> :exclude
				)
				ORDER BY date DESC, source DESC, sort_id DESC""")
				.param("cid", customerId)
				.param("exclude", excludeCaseId == null ? -1L : excludeCaseId)
				.query((rs, n) -> new HistoryEntry(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
						rs.getString(5)))
				.list();
	}

	public Optional<Product> findProductByName(String name) {
		return jdbc.sql("SELECT id, name, category, price, supplier FROM products WHERE name = :name")
				.param("name", name).query(SampleDataRepository::product).optional();
	}

	public List<Product> listProducts() {
		return jdbc.sql("SELECT id, name, category, price, supplier FROM products ORDER BY id")
				.query(SampleDataRepository::product).list();
	}

	private static Product product(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
		return new Product(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getDouble(4), rs.getString(5));
	}
}
