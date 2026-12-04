package pl.course.copilot.common;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

class ApiExceptionHandlerTest {

	@RestController
	static class ThrowingController {
		@GetMapping("/t/notfound")
		String notFound() {
			throw new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Nie znaleziono sprawy");
		}

		@GetMapping("/t/validation")
		String validation() {
			throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, "Dane są nieprawidłowe",
					Map.of("description", "Opis jest wymagany dla reklamacji (min. 10 znaków)"));
		}

		@GetMapping("/t/number/{n}")
		String number(@PathVariable int n) {
			return "ok";
		}

		@GetMapping("/t/gone")
		String gone() throws Exception {
			throw new org.springframework.web.context.request.async.AsyncRequestNotUsableException(
					"Servlet container error notification for disconnected client");
		}

		@GetMapping("/t/boom")
		String boom() {
			throw new IllegalStateException("secret internals");
		}
	}

	private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ThrowingController())
			.setControllerAdvice(new ApiExceptionHandler()).build();

	@Test
	void notFoundIsProblemJsonWithPolishDetailAndCode() throws Exception {
		mvc.perform(get("/t/notfound"))
				.andExpect(status().isNotFound())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.status", is(404)))
				.andExpect(jsonPath("$.detail", is("Nie znaleziono sprawy")))
				.andExpect(jsonPath("$.code", is("NOT_FOUND")));
	}

	@Test
	void validationCarriesFieldErrors() throws Exception {
		mvc.perform(get("/t/validation"))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.code", is("VALIDATION_FAILED")))
				.andExpect(jsonPath("$.fieldErrors.description",
						is("Opis jest wymagany dla reklamacji (min. 10 znaków)")));
	}

	@Test
	void typeMismatchIsBadRequest() throws Exception {
		mvc.perform(get("/t/number/abc"))
				.andExpect(status().isBadRequest())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.detail", is("Nieprawidłowe dane żądania")));
	}

	@Test
	void unexpectedIsGenericInternalError() throws Exception {
		mvc.perform(get("/t/boom"))
				.andExpect(status().isInternalServerError())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
				.andExpect(jsonPath("$.detail", is("Wystąpił nieoczekiwany błąd")))
				.andExpect(jsonPath("$.code", is("INTERNAL")))
				.andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("secret"))));
	}

	/** A client that went away during an SSE stream: nothing can be written, so no problem body and no error. */
	@Test
	void disconnectedClientGetsNoProblemBody() throws Exception {
		mvc.perform(get("/t/gone"))
				.andExpect(content().string(""));
	}
}
