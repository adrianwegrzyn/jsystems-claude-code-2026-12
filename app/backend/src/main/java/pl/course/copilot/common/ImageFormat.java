package pl.course.copilot.common;

/** Accepted upload formats. */
public enum ImageFormat {
	JPEG, PNG, WEBP;

	public String code() {
		return name();
	}
}
