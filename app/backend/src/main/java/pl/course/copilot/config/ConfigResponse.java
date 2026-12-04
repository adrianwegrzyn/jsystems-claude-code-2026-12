package pl.course.copilot.config;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Response of {@code GET /api/config}, ADR-001 section 4. Enum keys are codes; values are Polish labels. */
public record ConfigResponse(
		LocalDate businessDate,
		Features features,
		Limits limits,
		List<CodeLabel> equipmentCategories,
		Map<String, List<CodeLabel>> reasonCategories,
		Map<String, String> stageLabels,
		Map<String, String> decisionLabels,
		Map<String, String> nextStepLabels) {

	public record Features(boolean phase2, boolean phase3) {
	}

	public record Limits(
			int descriptionMinComplaint,
			int descriptionMax,
			int chatMessageMax,
			long imageMaxBytes,
			List<String> allowedFormats) {
	}

	public record CodeLabel(String code, String label) {
	}
}
