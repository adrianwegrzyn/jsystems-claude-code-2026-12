package pl.course.copilot.cases.validation;

import java.time.LocalDate;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.EquipmentCategory;
import pl.course.copilot.common.ReasonCategory;

/**
 * The JSON part {@code case} of {@code POST /api/cases}, ADR-001 section 4. Fields are nullable: missing
 * values are reported by {@link SubmissionValidator}, not rejected while binding.
 */
public record CaseSubmissionForm(
		CaseType type,
		String orderNumber,
		Long orderItemId,
		EquipmentCategory equipmentCategory,
		String modelName,
		LocalDate purchaseDate,
		ReasonCategory reasonCategory,
		String description,
		boolean continueWithoutOrder) {
}
