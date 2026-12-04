package pl.course.copilot.eval;

import java.time.LocalDate;
import java.util.Map;

import pl.course.copilot.common.Decision;
import pl.course.copilot.common.NextStep;

/**
 * One case of {@code eval-cases.yaml}. {@code businessDate} is null for the default date; {@code form} keeps the
 * YAML values as they are (strings, null) and is posted as the {@code case} part.
 */
public record EvalCase(
		String id,
		String title,
		LocalDate businessDate,
		Map<String, Object> form,
		String image,
		Decision expectedDecision,
		NextStep expectedNextStep,
		String reasonPl,
		Gate gate,
		LabelSource labelSource,
		boolean assumesNoUserDamage) {

	public String formType() {
		return String.valueOf(form.get("type"));
	}

	public String reasonCategory() {
		return String.valueOf(form.get("reasonCategory"));
	}
}
