package pl.course.copilot.rules;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.OrderVerification;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.sampledata.Product;

/**
 * Immutable snapshot of everything the rules need (ADR-003 section 3). The effective purchase date and
 * product are chosen by the caller: from the order when it is verified, otherwise from the form.
 *
 * @param orderStatus {@code completed}, {@code cancelled}, {@code pending} or null (only for a verified order)
 * @param purchaseDateSource {@code ORDER} or {@code FORM}
 */
public record RuleInput(
		CaseType caseType,
		ReasonCategory reasonCategory,
		OrderVerification orderVerification,
		String orderStatus,
		LocalDate effectivePurchaseDate,
		String purchaseDateSource,
		Long effectiveProductId,
		String effectiveProductName,
		String orderNumberEntered,
		LocalDate businessDate) {

	public RuleInput {
		Objects.requireNonNull(caseType, "caseType");
		Objects.requireNonNull(orderVerification, "orderVerification");
		Objects.requireNonNull(businessDate, "businessDate");
	}

	/** The same snapshot with another business date. */
	public RuleInput withBusinessDate(LocalDate date) {
		return new RuleInput(caseType, reasonCategory, orderVerification, orderStatus, effectivePurchaseDate,
				purchaseDateSource, effectiveProductId, effectiveProductName, orderNumberEntered, date);
	}

	/**
	 * The effective product of an unverified order: the product whose name equals the form model name,
	 * case-insensitive and trimmed; empty when none matches.
	 */
	public static Optional<Product> productByModelName(String formModelName, List<Product> products) {
		if (formModelName == null || formModelName.isBlank()) {
			return Optional.empty();
		}
		String wanted = formModelName.trim();
		return products.stream().filter(p -> p.name().trim().equalsIgnoreCase(wanted)).findFirst();
	}
}
