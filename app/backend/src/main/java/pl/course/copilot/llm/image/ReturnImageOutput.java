package pl.course.copilot.llm.image;

import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.ImageDescription.ImageQuality;
import pl.course.copilot.common.ImageDescription.SignsOfUse;
import pl.course.copilot.common.ImageDescription.Tristate;

/** Structured output of the IMAGE stage for a return (ADR-002 section 3.2). */
public record ReturnImageOutput(
		String deviceSeen,
		ImageQuality imageQuality,
		boolean damageVisible,
		String descriptionPl,
		SignsOfUse signsOfUse,
		Tristate appearsComplete,
		Tristate inOriginalBox,
		boolean resellableAsNew) {

	ImageDescription toDescription() {
		return new ImageDescription(deviceSeen, imageQuality, damageVisible, descriptionPl, signsOfUse,
				appearsComplete, inOriginalBox, resellableAsNew, null, null);
	}
}
