package pl.course.copilot.llm.preflight;

/** The environment cannot reach or does not match OpenRouter. The message never contains the key. */
public class PreflightException extends RuntimeException {

	public PreflightException(String message) {
		super(message);
	}

	public PreflightException(String message, Throwable cause) {
		super(message, cause);
	}
}
