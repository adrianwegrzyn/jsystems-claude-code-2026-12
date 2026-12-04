package pl.course.copilot.sampledata;

import java.util.List;

/** An order with its items and the customer's country. {@code status} is the stored text. */
public record OrderView(long id, long customerId, String customerCountry, String orderDate, String status,
		List<OrderItemView> items) {
}
