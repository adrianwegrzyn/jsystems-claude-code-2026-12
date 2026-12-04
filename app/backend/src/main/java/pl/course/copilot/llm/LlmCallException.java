package pl.course.copilot.llm;

/** A failed model call. {@code code} is a plain string until the orchestrator maps it to ErrorCode. */
public class LlmCallException extends RuntimeException {

	private final String code;
	private final int httpStatus;

	public LlmCallException(String code, int httpStatus, String message, Throwable cause) {
		super(message, cause);
		this.code = code;
		this.httpStatus = httpStatus;
	}

	public String code() {
		return code;
	}

	public int httpStatus() {
		return httpStatus;
	}
}
