package pl.course.copilot.llm.image;

import java.util.List;

import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.ImageDescription.ImageQuality;
import pl.course.copilot.common.ImageDescription.PlausibleCause;

/** Structured output of the IMAGE stage for a complaint (ADR-002 section 3.2). */
public record ComplaintImageOutput(
		String deviceSeen,
		ImageQuality imageQuality,
		boolean damageVisible,
		String descriptionPl,
		String damageType,
		List<PlausibleCause> plausibleCauses) {

	ImageDescription toDescription() {
		return new ImageDescription(deviceSeen, imageQuality, damageVisible, descriptionPl, null, null, null, null,
				damageType == null || damageType.isBlank() ? null : damageType, plausibleCauses);
	}
}
