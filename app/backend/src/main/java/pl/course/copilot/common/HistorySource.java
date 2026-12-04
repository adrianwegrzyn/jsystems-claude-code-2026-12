package pl.course.copilot.common;

/** Origin of a customer history entry. */
public enum HistorySource {
	HISTORICAL, APP_CASE;

	public String code() {
		return name();
	}
}
