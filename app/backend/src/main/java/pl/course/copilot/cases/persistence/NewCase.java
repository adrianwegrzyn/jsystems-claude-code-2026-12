package pl.course.copilot.cases.persistence;

import java.util.List;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.OrderVerification;
import pl.course.copilot.common.ReasonCategory;

/**
 * A case at submission time. {@code form} is the submitted form as any JSON-serialisable document.
 * Order, customer and product ids are null when the order was not verified.
 */
public record NewCase(
		CaseType caseType,
		ReasonCategory reasonCategory,
		Object form,
		OrderVerification orderVerification,
		String orderNumberEntered,
		Long orderId,
		Long orderItemId,
		Long customerId,
		Long productId,
		List<Difference> differences,
		String purchaseDateEffective,
		String businessDate) {
}
