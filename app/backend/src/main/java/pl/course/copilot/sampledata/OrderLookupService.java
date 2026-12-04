package pl.course.copilot.sampledata;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import pl.course.copilot.common.ApiException;
import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.EquipmentCategory;
import pl.course.copilot.common.ErrorCode;
import pl.course.copilot.common.HistorySource;
import pl.course.copilot.config.AppProperties;

/** Order lookup with items, customer country and customer history (ADR-001 section 5). */
@Service
public class OrderLookupService {

	static final String NOT_A_NUMBER = "Numer zamówienia musi być liczbą";

	private static final Pattern DIGITS = Pattern.compile("[0-9]{1,18}");

	private final SampleDataRepository sampleData;
	private final AppProperties props;

	public OrderLookupService(SampleDataRepository sampleData, AppProperties props) {
		this.sampleData = sampleData;
		this.props = props;
	}

	/** Looks up the order by the raw path value; 400 when it is not a positive integer, 404 when unknown. */
	public OrderLookupResponse lookup(String rawOrderNumber) {
		long id = parse(rawOrderNumber);
		OrderView order = sampleData.findOrder(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
				ErrorCode.NOT_FOUND, "Nie znaleziono zamówienia o numerze " + id));
		List<OrderLookupResponse.Entry> all = sampleData.findCustomerHistory(order.customerId()).stream()
				.map(OrderLookupService::entry).toList();
		int limit = props.limits().historyEntries();
		List<OrderLookupResponse.Entry> shown = all.size() > limit ? all.subList(0, limit) : all;
		return new OrderLookupResponse(order.id(), order.orderDate(), order.status(), order.customerCountry(),
				items(order), new OrderLookupResponse.History(List.copyOf(shown), all.size() - shown.size()));
	}

	/** The order part for the case view; empty when the order does not exist. */
	public Optional<OrderLookupResponse.OrderSummary> summary(long orderId) {
		return sampleData.findOrder(orderId).map(o -> new OrderLookupResponse.OrderSummary(o.id(), o.orderDate(),
				o.status(), o.customerCountry(), items(o)));
	}

	static long parse(String raw) {
		if (raw == null || !DIGITS.matcher(raw).matches()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, NOT_A_NUMBER);
		}
		long value = Long.parseLong(raw);
		if (value <= 0) {
			throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, NOT_A_NUMBER);
		}
		return value;
	}

	private static List<OrderLookupResponse.Item> items(OrderView order) {
		return order.items().stream().map(i -> new OrderLookupResponse.Item(i.id(), i.productId(), i.productName(),
				EquipmentCategory.fromSampleValue(i.category()), i.unitPrice())).toList();
	}

	/**
	 * Historical rows hold lower-case values ("complaint", "partial refund"); application cases hold the
	 * codes ("RETURN", "ACCEPTED"). Both map to the API enums.
	 */
	private static OrderLookupResponse.Entry entry(HistoryEntry e) {
		return new OrderLookupResponse.Entry(e.date(), e.productName(), CaseType.valueOf(normalize(e.type())),
				e.decision() == null ? null : Decision.valueOf(normalize(e.decision())),
				HistorySource.valueOf(e.source()));
	}

	private static String normalize(String stored) {
		return stored.trim().toUpperCase(Locale.ROOT).replace(' ', '_');
	}
}
