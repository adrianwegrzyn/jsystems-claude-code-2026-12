package pl.course.copilot.cases.submit;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import pl.course.copilot.cases.persistence.Difference;
import pl.course.copilot.cases.persistence.NewCase;
import pl.course.copilot.cases.persistence.NewCaseImage;
import pl.course.copilot.cases.validation.CaseSubmissionForm;
import pl.course.copilot.cases.validation.ImagePart;
import pl.course.copilot.cases.validation.OrderContext;
import pl.course.copilot.cases.validation.SubmissionValidator;
import pl.course.copilot.common.ApiException;
import pl.course.copilot.common.EquipmentCategory;
import pl.course.copilot.common.ErrorCode;
import pl.course.copilot.common.OrderVerification;
import pl.course.copilot.config.AppProperties;
import pl.course.copilot.imaging.ImageNormalizer;
import pl.course.copilot.imaging.ImageRejectedException;
import pl.course.copilot.imaging.NormalizedImage;
import pl.course.copilot.rules.RuleInput;
import pl.course.copilot.sampledata.OrderItemView;
import pl.course.copilot.sampledata.OrderView;
import pl.course.copilot.sampledata.Product;
import pl.course.copilot.sampledata.SampleDataRepository;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Turns the multipart request of {@code POST /api/cases} into a case ready to insert: parses the JSON part,
 * validates everything at once (form, order number, order item, image), resolves the order and computes the
 * differences and the effective purchase date and product (ADR-001 section 5, ADR-003 section 3.1, PRD flow 4.7).
 */
@Component
public class SubmissionIntake {

	static final String INVALID_REQUEST = "Nieprawidłowe dane żądania";
	static final String NOT_A_NUMBER = "Numer zamówienia musi być liczbą";
	static final String PICK_ITEM = "Wybierz pozycję zamówienia";
	private static final Pattern DIGITS = Pattern.compile("[0-9]{1,18}");

	/** The case and its reduced image; both are written in one transaction by the repository. */
	public record Accepted(NewCase newCase, NewCaseImage image) {
	}

	private final SubmissionValidator validator;
	private final ImageNormalizer normalizer;
	private final SampleDataRepository sampleData;
	private final AppProperties props;
	private final JsonMapper mapper;

	public SubmissionIntake(SubmissionValidator validator, ImageNormalizer normalizer, SampleDataRepository sampleData,
			AppProperties props, JsonMapper mapper) {
		this.validator = validator;
		this.normalizer = normalizer;
		this.sampleData = sampleData;
		this.props = props;
		// missing fields are reported by the validator, so a missing primitive must not fail the binding
		this.mapper = mapper.rebuild().disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES).build();
	}

	/** @throws ApiException 400 with every field error, or 400 without field errors for an unreadable JSON part */
	public Accepted accept(String casePart, List<MultipartFile> imageParts) {
		CaseSubmissionForm form = parse(casePart);
		List<MultipartFile> files = imageParts == null ? List.<MultipartFile>of()
				: imageParts.stream().filter(f -> !f.isEmpty()).toList();

		String raw = form.orderNumber() == null || form.orderNumber().isBlank() ? null : form.orderNumber().trim();
		Map<String, String> extra = new LinkedHashMap<>();
		OrderView order = null;
		OrderVerification verification = raw == null ? OrderVerification.NOT_PROVIDED : OrderVerification.NOT_FOUND;
		if (raw != null) {
			if (!DIGITS.matcher(raw).matches() || Long.parseLong(raw) <= 0) {
				extra.put("orderNumber", NOT_A_NUMBER);
				verification = OrderVerification.NOT_PROVIDED;
			}
			else {
				order = sampleData.findOrder(Long.parseLong(raw)).orElse(null);
				if (order != null) {
					verification = OrderVerification.VERIFIED;
				}
			}
		}
		OrderContext context = raw == null || extra.containsKey("orderNumber") ? null
				: new OrderContext(order != null, order == null ? 0 : order.items().size());

		Map<String, String> errors = new LinkedHashMap<>(validator.validate(form, new ImagePart(files.size()), context));
		extra.forEach(errors::putIfAbsent);

		OrderItemView item = null;
		if (order != null) {
			item = selectItem(order, form.orderItemId());
			if (item == null) {
				errors.putIfAbsent("orderItemId", PICK_ITEM);
			}
		}

		NormalizedImage normalized = null;
		if (files.size() == 1) {
			try {
				normalized = normalizer.normalize(files.get(0).getBytes());
			}
			catch (ImageRejectedException e) {
				errors.put(e.field(), e.detailPl());
			}
			catch (IOException e) {
				errors.put("image", "Nie udało się odczytać zdjęcia");
			}
		}
		if (!errors.isEmpty()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, INVALID_REQUEST, errors);
		}

		return new Accepted(newCase(form, raw, verification, order, item),
				new NewCaseImage(normalized.jpeg(), normalized.width(), normalized.height(),
						normalized.originalFormat(), normalized.originalBytes()));
	}

	private CaseSubmissionForm parse(String casePart) {
		if (casePart == null) {
			throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, INVALID_REQUEST);
		}
		CaseSubmissionForm form;
		try {
			form = mapper.readValue(casePart, CaseSubmissionForm.class);
		}
		catch (RuntimeException e) {
			throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, INVALID_REQUEST);
		}
		if (form == null) {
			throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, INVALID_REQUEST);
		}
		return form;
	}

	/** The chosen item; the only item when the order has one; null when a given id is not in the order. */
	private static OrderItemView selectItem(OrderView order, Long itemId) {
		if (itemId != null) {
			return order.items().stream().filter(i -> i.id() == itemId).findFirst().orElse(null);
		}
		if (order.items().size() == 1 || order.items().size() > 3) {
			return order.items().isEmpty() ? null : order.items().get(0);
		}
		return null;
	}

	private NewCase newCase(CaseSubmissionForm form, String raw, OrderVerification verification, OrderView order,
			OrderItemView item) {
		List<Difference> differences = new ArrayList<>();
		LocalDate purchaseDate = form.purchaseDate();
		Long productId;
		boolean verified = verification == OrderVerification.VERIFIED;
		if (verified) {
			purchaseDate = LocalDate.parse(order.orderDate().trim().substring(0, 10));
			productId = item.productId();
			EquipmentCategory orderCategory = EquipmentCategory.fromSampleValue(item.category());
			if (form.equipmentCategory() != orderCategory) {
				differences.add(new Difference("equipmentCategory", form.equipmentCategory().labelPl(),
						orderCategory.labelPl()));
			}
			if (!form.modelName().trim().equalsIgnoreCase(item.productName().trim())) {
				differences.add(new Difference("modelName", form.modelName().trim(), item.productName()));
			}
			if (!form.purchaseDate().equals(purchaseDate)) {
				differences.add(new Difference("purchaseDate", form.purchaseDate().toString(), purchaseDate.toString()));
			}
		}
		else {
			productId = RuleInput.productByModelName(form.modelName(), sampleData.listProducts()).map(Product::id)
					.orElse(null);
		}
		return new NewCase(form.type(), form.reasonCategory(), form, verification, raw,
				verified ? order.id() : null, verified ? item.id() : null, verified ? order.customerId() : null,
				productId, differences, purchaseDate.toString(), props.businessDate().toString());
	}
}
