package pl.course.copilot.cases.submit;

import java.util.Map;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import pl.course.copilot.common.ErrorCode;

/**
 * Spring rejects an upload above {@code spring.servlet.multipart.max-file-size} (10 MB) before the controller runs;
 * this turns that into the field error of AC-12. It must rank above the generic handler of {@code ApiExceptionHandler}.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SubmitExceptionAdvice {

	static final String TOO_LARGE = "Plik przekracza limit 10 MB";

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	public ResponseEntity<ProblemDetail> tooLarge(MaxUploadSizeExceededException ex) {
		ProblemDetail pd = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Nieprawidłowe dane żądania");
		pd.setProperty("code", ErrorCode.VALIDATION_FAILED.code());
		pd.setProperty("fieldErrors", Map.of("image", TOO_LARGE));
		return ResponseEntity.status(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(pd);
	}
}
