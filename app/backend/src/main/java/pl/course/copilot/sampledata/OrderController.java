package pl.course.copilot.sampledata;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** {@code GET /api/orders/{orderNumber}}, ADR-001 section 5. */
@RestController
public class OrderController {

	private final OrderLookupService service;

	public OrderController(OrderLookupService service) {
		this.service = service;
	}

	@GetMapping("/api/orders/{orderNumber}")
	public OrderLookupResponse lookup(@PathVariable String orderNumber) {
		return service.lookup(orderNumber);
	}
}
