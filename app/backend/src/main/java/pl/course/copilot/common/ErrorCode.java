package pl.course.copilot.common;

/**
 * Error codes of the API and of stage errors. {@code MODEL_HTTP_ERROR} stands for the ADR text
 * {@code MODEL_HTTP_<status>}; the HTTP status is carried separately.
 */
public enum ErrorCode {
	VALIDATION_FAILED,
	NOT_FOUND,
	CONFLICT,
	MODEL_TIMEOUT,
	MODEL_HTTP_ERROR,
	MODEL_INVALID_OUTPUT,
	JEV_INVALID_ANSWER,
	JEV_REFUSAL,
	NUMBER_MISMATCH,
	CLIENT_ABORTED,
	INTERNAL;

	public String code() {
		return name();
	}
}
