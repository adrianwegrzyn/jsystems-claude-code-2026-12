package pl.course.copilot.common;

import java.util.Map;

import org.springframework.http.HttpStatus;

/** Exception carrying an HTTP status, an {@link ErrorCode} and a Polish detail. */
public class ApiException extends RuntimeException {

	private final HttpStatus status;
	private final ErrorCode code;
	private final Map<String, String> fieldErrors;

	public ApiException(HttpStatus status, ErrorCode code, String detailPl) {
		this(status, code, detailPl, null);
	}

	public ApiException(HttpStatus status, ErrorCode code, String detailPl, Map<String, String> fieldErrors) {
		super(detailPl);
		this.status = status;
		this.code = code;
		this.fieldErrors = fieldErrors == null ? null : Map.copyOf(fieldErrors);
	}

	public HttpStatus status() {
		return status;
	}

	public ErrorCode code() {
		return code;
	}

	/** Polish detail shown to the user. */
	public String detailPl() {
		return getMessage();
	}

	/** Field to Polish message; null when this is not a field validation error. */
	public Map<String, String> fieldErrors() {
		return fieldErrors;
	}
}
