package pl.course.copilot.llm;

import pl.course.copilot.common.ErrorCode;

/**
 * A failed model stage (IMAGE or JEV). {@code message} is technical and Polish-free; the pipeline stores
 * {@code code} and {@code httpStatus} separately and {@code rawResponse} in {@code stage_runs.raw_response_json}.
 */
public class StageFailure extends RuntimeException {

	private final ErrorCode code;
	private final Integer httpStatus;
	private final String rawResponse;

	public StageFailure(ErrorCode code, Integer httpStatus, String message, String rawResponse, Throwable cause) {
		super(message, cause);
		this.code = code;
		this.httpStatus = httpStatus;
		this.rawResponse = rawResponse;
	}

	public StageFailure(ErrorCode code, String message) {
		this(code, null, message, null, null);
	}

	public ErrorCode code() {
		return code;
	}

	/** HTTP status for {@code MODEL_HTTP_ERROR}, otherwise null. */
	public Integer httpStatus() {
		return httpStatus;
	}

	/** Raw model answer for diagnosis, or null. */
	public String rawResponse() {
		return rawResponse;
	}
}
