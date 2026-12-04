package pl.course.copilot.sampledata;

import java.util.List;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.EquipmentCategory;
import pl.course.copilot.common.HistorySource;

/** Response of {@code GET /api/orders/{orderNumber}} (ADR-001 section 4). The customer name is never included. */
public record OrderLookupResponse(
		long orderNumber,
		String orderDate,
		String status,
		String customerCountry,
		List<Item> items,
		History history) {

	public record Item(long itemId, long productId, String productName, EquipmentCategory equipmentCategory,
			double unitPrice) {
	}

	/** Up to the configured number of newest entries and the number of older ones that are not listed. */
	public record History(List<Entry> entries, int remainingCount) {
	}

	/** {@code decision} is null when the case has no decision yet. */
	public record Entry(String date, String productName, CaseType type, Decision decision, HistorySource source) {
	}

	/** The order part only; used inside the case view. */
	public record OrderSummary(
			long orderNumber,
			String orderDate,
			String status,
			String customerCountry,
			List<Item> items) {
	}
}
