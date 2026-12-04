package pl.course.copilot.common;

/** Stage progress state. */
public enum StageStatus {
	STARTED, COMPLETED, FAILED;

	public String code() {
		return name();
	}
}
