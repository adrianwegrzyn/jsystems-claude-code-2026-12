package pl.course.copilot.cases.validation;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import pl.course.copilot.common.ApiException;
import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.ErrorCode;
import pl.course.copilot.config.AppProperties;

/**
 * Pure validation of a case submission, ADR-001 section 5 and D-001-2. Collects every field error at once.
 * Field names are the JSON names of {@link CaseSubmissionForm}; the image is reported as {@code image}.
 */
@Component
public class SubmissionValidator {

	static final String INVALID_REQUEST = "Nieprawidłowe dane żądania";

	private final LocalDate businessDate;
	private final int descriptionMinComplaint;
	private final int descriptionMax;

	public SubmissionValidator(AppProperties properties) {
		this.businessDate = properties.businessDate();
		this.descriptionMinComplaint = properties.limits().descriptionMinComplaint();
		this.descriptionMax = properties.limits().descriptionMax();
	}

	/**
	 * Returns field to Polish message in form order; an empty map means the submission is valid.
	 *
	 * @param image nullable; {@code null} or count 0 means no image part was sent
	 * @param order nullable; {@code null} when no order lookup was made
	 */
	public Map<String, String> validate(CaseSubmissionForm form, ImagePart image, OrderContext order) {
		Map<String, String> errors = new LinkedHashMap<>();

		if (form.type() == null) {
			errors.put("type", "Wybierz typ zgłoszenia");
		}
		if (form.reasonCategory() == null) {
			errors.put("reasonCategory", "Wybierz kategorię przyczyny");
		} else if (form.type() != null && form.reasonCategory().type() != form.type()) {
			errors.put("reasonCategory", "Kategoria przyczyny nie pasuje do typu zgłoszenia");
		}

		if (order != null && order.found() && order.itemCount() >= 2 && order.itemCount() <= 3
				&& form.orderItemId() == null) {
			errors.put("orderItemId", "Wybierz pozycję zamówienia");
		}

		if (form.equipmentCategory() == null) {
			errors.put("equipmentCategory", "Wybierz kategorię sprzętu");
		}
		if (form.modelName() == null || form.modelName().isBlank()) {
			errors.put("modelName", "Podaj model urządzenia");
		}

		if (form.purchaseDate() == null) {
			errors.put("purchaseDate", "Podaj datę zakupu");
		} else if (form.purchaseDate().isAfter(businessDate)) {
			errors.put("purchaseDate", "Data zakupu nie może być późniejsza niż " + businessDate);
		}

		String description = form.description();
		if (form.type() == CaseType.COMPLAINT) {
			int trimmedLength = description == null ? 0 : description.trim().length();
			if (trimmedLength < descriptionMinComplaint) {
				errors.put("description", "Opis jest wymagany dla reklamacji (min. " + descriptionMinComplaint
						+ " znaków)");
			}
		}
		if (description != null && description.length() > descriptionMax) {
			errors.put("description", "Opis może mieć maksymalnie " + descriptionMax + " znaków");
		}

		int imageCount = image == null ? 0 : image.count();
		if (imageCount == 0) {
			errors.put("image", "Dodaj zdjęcie urządzenia");
		} else if (imageCount > 1) {
			errors.put("image", "Dodaj dokładnie jedno zdjęcie");
		}

		return errors;
	}

	/**
	 * Same checks as {@link #validate}, thrown as {@code 400} {@link ApiException} with {@code fieldErrors} so that
	 * {@code ApiExceptionHandler} renders problem+json. Bean Validation on the controller argument must not be used:
	 * {@code MethodArgumentNotValidException} is not mapped and would become a 500.
	 */
	public void requireValid(CaseSubmissionForm form, ImagePart image, OrderContext order) {
		Map<String, String> errors = validate(form, image, order);
		if (!errors.isEmpty()) {
			throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, INVALID_REQUEST, errors);
		}
	}
}
