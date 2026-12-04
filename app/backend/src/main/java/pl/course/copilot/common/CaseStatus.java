package pl.course.copilot.common;

/** Case state machine, ADR-001 section 3.3. */
public enum CaseStatus {
	PROCESSING, AWAITING_DECISION, FAILED, CLOSED;

	public String code() {
		return name();
	}
}
