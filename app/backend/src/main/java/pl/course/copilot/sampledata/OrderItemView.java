package pl.course.copilot.sampledata;

public record OrderItemView(long id, long productId, String productName, String category, int quantity,
		double unitPrice) {
}
