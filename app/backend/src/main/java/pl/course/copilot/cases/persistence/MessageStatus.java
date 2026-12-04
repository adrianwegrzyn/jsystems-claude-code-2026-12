package pl.course.copilot.cases.persistence;

/** Completion state of a chat message (ADR-004 section 4). */
public enum MessageStatus {
	COMPLETE, STOPPED, FAILED
}
