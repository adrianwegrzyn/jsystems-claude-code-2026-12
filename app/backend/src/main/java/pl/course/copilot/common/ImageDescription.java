package pl.course.copilot.common;

import java.util.List;

/**
 * Structured output of the IMAGE stage, ADR-002 section 3.2. Return-only and complaint-only
 * fields are null in the other scenario.
 */
public record ImageDescription(
		String deviceSeen,
		ImageQuality imageQuality,
		boolean damageVisible,
		String descriptionPl,
		SignsOfUse signsOfUse,
		Tristate appearsComplete,
		Tristate inOriginalBox,
		Boolean resellableAsNew,
		String damageType,
		List<PlausibleCause> plausibleCauses) {

	public enum ImageQuality { OK, UNCLEAR, NOT_A_DEVICE }

	public enum SignsOfUse { NONE, MINOR, CLEAR }

	public enum Tristate { YES, NO, UNKNOWN }

	public enum Cause { USER_MECHANICAL, USER_LIQUID, DEFECT, UNKNOWN }

	public record PlausibleCause(Cause cause, String explanationPl) {
	}
}
