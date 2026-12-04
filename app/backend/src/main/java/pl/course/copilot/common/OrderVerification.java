package pl.course.copilot.common;

/** Order verification outcome. */
public enum OrderVerification {
	VERIFIED, NOT_FOUND, NOT_PROVIDED;

	public String code() {
		return name();
	}
}
