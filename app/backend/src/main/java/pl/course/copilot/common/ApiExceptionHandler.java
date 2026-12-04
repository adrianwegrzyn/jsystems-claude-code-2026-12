package pl.course.copilot.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Maps exceptions to RFC 9457 problem details with a Polish {@code detail}, ADR-001 section 3.2. */
@RestControllerAdvice
public class ApiExceptionHandler {

	static final String INVALID_REQUEST = "Nieprawidłowe dane żądania";
	static final String UNEXPECTED = "Wystąpił nieoczekiwany błąd";

	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	@ExceptionHandler(ApiException.class)
	public ResponseEntity<ProblemDetail> handleApi(ApiException ex) {
		ProblemDetail pd = problem(ex.status(), ex.code(), ex.detailPl());
		if (ex.fieldErrors() != null) {
			pd.setProperty("fieldErrors", ex.fieldErrors());
		}
		return response(pd);
	}

	@ExceptionHandler({ MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class })
	public ResponseEntity<ProblemDetail> handleBadRequest(Exception ex) {
		return response(problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, INVALID_REQUEST));
	}

	/**
	 * The client of an SSE stream went away (Stop, closed tab): the response can no longer be written, so nothing is
	 * returned and the event is not an error. The streaming services save the partial result themselves.
	 */
	@ExceptionHandler(AsyncRequestNotUsableException.class)
	public void handleDisconnected(AsyncRequestNotUsableException ex) {
		log.debug("Client disconnected: {}", ex.getMessage());
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex) {
		log.error("Unexpected error", ex);
		return response(problem(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL, UNEXPECTED));
	}

	private static ProblemDetail problem(HttpStatus status, ErrorCode code, String detail) {
		ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
		pd.setProperty("code", code.code());
		return pd;
	}

	private static ResponseEntity<ProblemDetail> response(ProblemDetail pd) {
		return ResponseEntity.status(pd.getStatus()).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(pd);
	}
}
