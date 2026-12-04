package pl.course.copilot.cases.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import pl.course.copilot.common.ApiException;
import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.EquipmentCategory;
import pl.course.copilot.common.ErrorCode;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.config.AppProperties;

class SubmissionValidatorTest {

	private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 12, 4);
	private static final String DESCRIPTION_MIN_MSG = "Opis jest wymagany dla reklamacji (min. 10 znaków)";
	private static final String DESCRIPTION_MAX_MSG = "Opis może mieć maksymalnie 2000 znaków";
	private static final ImagePart ONE_IMAGE = new ImagePart(1);

	private final SubmissionValidator validator = new SubmissionValidator(properties());

	private static AppProperties properties() {
		return new AppProperties(BUSINESS_DATE,
				new AppProperties.Limits(10, 2000, 1000, 10_485_760L, 20),
				null, null, null, null, null, null, null, null, null);
	}

	private static CaseSubmissionForm returnForm() {
		return new CaseSubmissionForm(CaseType.RETURN, null, null, EquipmentCategory.LAPTOP, "ThinkPad X1",
				LocalDate.of(2026, 11, 1), ReasonCategory.CHANGED_MIND, "", false);
	}

	private static CaseSubmissionForm complaintForm(String description) {
		return new CaseSubmissionForm(CaseType.COMPLAINT, null, null, EquipmentCategory.SMARTPHONE, "Pixel 9",
				LocalDate.of(2026, 11, 1), ReasonCategory.BATTERY_ISSUE, description, false);
	}

	@Test
	void validReturnWithOneImageHasNoErrors() {
		assertThat(validator.validate(returnForm(), ONE_IMAGE, null)).isEmpty();
	}

	@Test
	void missingTypeIsReported() {
		CaseSubmissionForm form = new CaseSubmissionForm(null, null, null, EquipmentCategory.LAPTOP, "X",
				LocalDate.of(2026, 11, 1), ReasonCategory.CHANGED_MIND, "", false);
		assertThat(validator.validate(form, ONE_IMAGE, null)).containsEntry("type", "Wybierz typ zgłoszenia");
	}

	@Test
	void missingReasonCategoryIsReported() {
		CaseSubmissionForm form = new CaseSubmissionForm(CaseType.RETURN, null, null, EquipmentCategory.LAPTOP, "X",
				LocalDate.of(2026, 11, 1), null, "", false);
		assertThat(validator.validate(form, ONE_IMAGE, null))
				.containsEntry("reasonCategory", "Wybierz kategorię przyczyny");
	}

	@Test
	void reasonCategoryOfAnotherTypeIsReported() {
		CaseSubmissionForm form = new CaseSubmissionForm(CaseType.RETURN, null, null, EquipmentCategory.LAPTOP, "X",
				LocalDate.of(2026, 11, 1), ReasonCategory.BATTERY_ISSUE, "", false);
		assertThat(validator.validate(form, ONE_IMAGE, null))
				.containsEntry("reasonCategory", "Kategoria przyczyny nie pasuje do typu zgłoszenia");
	}

	@Test
	void purchaseDateEqualToBusinessDateIsValid() {
		CaseSubmissionForm form = withPurchaseDate(returnForm(), BUSINESS_DATE);
		assertThat(validator.validate(form, ONE_IMAGE, null)).isEmpty();
	}

	@Test
	void purchaseDateAfterBusinessDateIsReportedWithBusinessDate() {
		CaseSubmissionForm form = withPurchaseDate(returnForm(), BUSINESS_DATE.plusDays(1));
		assertThat(validator.validate(form, ONE_IMAGE, null))
				.containsEntry("purchaseDate", "Data zakupu nie może być późniejsza niż 2026-12-04");
	}

	@Test
	void missingPurchaseDateIsReported() {
		CaseSubmissionForm form = withPurchaseDate(returnForm(), null);
		assertThat(validator.validate(form, ONE_IMAGE, null)).containsEntry("purchaseDate", "Podaj datę zakupu");
	}

	@Test
	void complaintDescriptionOfNineCharactersIsRejected() {
		assertThat(validator.validate(complaintForm("123456789"), ONE_IMAGE, null))
				.containsEntry("description", DESCRIPTION_MIN_MSG);
	}

	@Test
	void complaintDescriptionOfTenCharactersIsValid() {
		assertThat(validator.validate(complaintForm("1234567890"), ONE_IMAGE, null)).isEmpty();
	}

	@Test
	void complaintDescriptionIsTrimmedBeforeTheMinimumCheck() {
		assertThat(validator.validate(complaintForm("   123456789   "), ONE_IMAGE, null))
				.containsEntry("description", DESCRIPTION_MIN_MSG);
	}

	@Test
	void complaintWithMissingDescriptionIsRejected() {
		assertThat(validator.validate(complaintForm(null), ONE_IMAGE, null))
				.containsEntry("description", DESCRIPTION_MIN_MSG);
	}

	@Test
	void returnWithEmptyDescriptionIsValid() {
		assertThat(validator.validate(returnForm(), ONE_IMAGE, null)).doesNotContainKey("description");
	}

	@Test
	void descriptionOf2000CharactersIsValidForReturn() {
		CaseSubmissionForm form = withDescription(returnForm(), "a".repeat(2000));
		assertThat(validator.validate(form, ONE_IMAGE, null)).isEmpty();
	}

	@Test
	void descriptionOf2001CharactersIsRejectedForReturn() {
		CaseSubmissionForm form = withDescription(returnForm(), "a".repeat(2001));
		assertThat(validator.validate(form, ONE_IMAGE, null)).containsEntry("description", DESCRIPTION_MAX_MSG);
	}

	@Test
	void descriptionOf2001CharactersIsRejectedForComplaint() {
		assertThat(validator.validate(complaintForm("a".repeat(2001)), ONE_IMAGE, null))
				.containsEntry("description", DESCRIPTION_MAX_MSG);
	}

	@Test
	void missingImageIsReported() {
		assertThat(validator.validate(returnForm(), null, null)).containsEntry("image", "Dodaj zdjęcie urządzenia");
	}

	@Test
	void zeroImagesIsReportedAsMissing() {
		assertThat(validator.validate(returnForm(), new ImagePart(0), null))
				.containsEntry("image", "Dodaj zdjęcie urządzenia");
	}

	@Test
	void twoImagesAreReported() {
		assertThat(validator.validate(returnForm(), new ImagePart(2), null))
				.containsEntry("image", "Dodaj dokładnie jedno zdjęcie");
	}

	@Test
	void orderWithTwoItemsRequiresOrderItemId() {
		assertThat(validator.validate(returnForm(), ONE_IMAGE, new OrderContext(true, 2)))
				.containsEntry("orderItemId", "Wybierz pozycję zamówienia");
	}

	@Test
	void orderWithThreeItemsRequiresOrderItemId() {
		assertThat(validator.validate(returnForm(), ONE_IMAGE, new OrderContext(true, 3)))
				.containsEntry("orderItemId", "Wybierz pozycję zamówienia");
	}

	@Test
	void orderWithTwoItemsAndSelectedItemIsValid() {
		CaseSubmissionForm form = withOrderItem(returnForm(), 42L);
		assertThat(validator.validate(form, ONE_IMAGE, new OrderContext(true, 2))).isEmpty();
	}

	@Test
	void orderWithOneItemDoesNotRequireOrderItemId() {
		assertThat(validator.validate(returnForm(), ONE_IMAGE, new OrderContext(true, 1))).isEmpty();
	}

	@Test
	void notFoundOrderDoesNotRequireOrderItemId() {
		assertThat(validator.validate(returnForm(), ONE_IMAGE, new OrderContext(false, 0))).isEmpty();
	}

	@Test
	void missingEquipmentCategoryIsReported() {
		CaseSubmissionForm form = new CaseSubmissionForm(CaseType.RETURN, null, null, null, "X",
				LocalDate.of(2026, 11, 1), ReasonCategory.CHANGED_MIND, "", false);
		assertThat(validator.validate(form, ONE_IMAGE, null))
				.containsEntry("equipmentCategory", "Wybierz kategorię sprzętu");
	}

	@Test
	void blankModelNameIsReported() {
		CaseSubmissionForm form = new CaseSubmissionForm(CaseType.RETURN, null, null, EquipmentCategory.LAPTOP, "   ",
				LocalDate.of(2026, 11, 1), ReasonCategory.CHANGED_MIND, "", false);
		assertThat(validator.validate(form, ONE_IMAGE, null)).containsEntry("modelName", "Podaj model urządzenia");
	}

	@Test
	void nullModelNameIsReported() {
		CaseSubmissionForm form = new CaseSubmissionForm(CaseType.RETURN, null, null, EquipmentCategory.LAPTOP, null,
				LocalDate.of(2026, 11, 1), ReasonCategory.CHANGED_MIND, "", false);
		assertThat(validator.validate(form, ONE_IMAGE, null)).containsEntry("modelName", "Podaj model urządzenia");
	}

	@Test
	void allErrorsAreCollectedAtOnceInFormOrder() {
		CaseSubmissionForm form = new CaseSubmissionForm(null, null, null, null, " ", null, null, null, false);
		Map<String, String> errors = validator.validate(form, null, null);
		assertThat(errors.keySet()).containsExactly("type", "reasonCategory", "equipmentCategory", "modelName",
				"purchaseDate", "image");
	}

	@Test
	void descriptionDateImageAndOrderErrorsAreCollectedTogether() {
		CaseSubmissionForm form = new CaseSubmissionForm(CaseType.COMPLAINT, null, null, EquipmentCategory.LAPTOP,
				"X", BUSINESS_DATE.plusDays(3), ReasonCategory.CHANGED_MIND, "short", false);
		assertThat(validator.validate(form, new ImagePart(3), new OrderContext(true, 2))).containsOnlyKeys(
				"reasonCategory", "purchaseDate", "description", "image", "orderItemId");
	}

	@Test
	void requireValidDoesNothingForValidSubmission() {
		assertThatCode(() -> validator.requireValid(returnForm(), ONE_IMAGE, null)).doesNotThrowAnyException();
	}

	@Test
	void requireValidThrowsValidationFailureWithAllFieldErrors() {
		CaseSubmissionForm form = new CaseSubmissionForm(null, null, null, null, null, null, null, null, false);
		assertThatThrownBy(() -> validator.requireValid(form, null, null))
				.isInstanceOfSatisfying(ApiException.class, ex -> {
					assertThat(ex.status()).isEqualTo(HttpStatus.BAD_REQUEST);
					assertThat(ex.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
					assertThat(ex.fieldErrors()).containsKeys("type", "reasonCategory", "equipmentCategory",
							"modelName", "purchaseDate", "image");
				});
	}

	private static CaseSubmissionForm withPurchaseDate(CaseSubmissionForm f, LocalDate date) {
		return new CaseSubmissionForm(f.type(), f.orderNumber(), f.orderItemId(), f.equipmentCategory(),
				f.modelName(), date, f.reasonCategory(), f.description(), f.continueWithoutOrder());
	}

	private static CaseSubmissionForm withDescription(CaseSubmissionForm f, String description) {
		return new CaseSubmissionForm(f.type(), f.orderNumber(), f.orderItemId(), f.equipmentCategory(),
				f.modelName(), f.purchaseDate(), f.reasonCategory(), description, f.continueWithoutOrder());
	}

	private static CaseSubmissionForm withOrderItem(CaseSubmissionForm f, Long itemId) {
		return new CaseSubmissionForm(f.type(), "1001", itemId, f.equipmentCategory(),
				f.modelName(), f.purchaseDate(), f.reasonCategory(), f.description(), f.continueWithoutOrder());
	}
}
