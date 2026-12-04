package pl.course.copilot.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

/** AC-36, ADR-001 section 5: the exact Polish texts, statuses and the order of the checks. */
class ChatValidationIT extends ChatItSupport {

	private JsonNode problem(Plain p, int status) {
		assertThat(p.status()).as(p.body()).isEqualTo(status);
		assertThat(p.contentType()).startsWith("application/problem+json");
		return json.readTree(p.body());
	}

	@Test
	void anEmptyMessageIsRejected() {
		long caseId = chatCase();
		int before = savedMessages(caseId).size();
		for (String body : List.of("{\"content\":\"\"}", "{\"content\":\"   \\n \"}", "{}", "{\"content\":null}")) {
			JsonNode p = problem(sendPlain(chatRequest(caseId, body)), 400);
			assertThat(p.get("detail").asString()).as(body).isEqualTo("Wiadomość nie może być pusta");
		}
		assertThat(savedMessages(caseId)).hasSize(before);
	}

	@Test
	void aMessageOf2001CharactersIsRejectedAndNothingIsSaved() {
		long caseId = chatCase();
		int before = savedMessages(caseId).size();
		JsonNode p = problem(sendPlain(chatRequestFor(caseId, "a".repeat(2001))), 400);
		assertThat(p.get("detail").asString()).isEqualTo("Wiadomość może mieć maksymalnie 2000 znaków");
		assertThat(savedMessages(caseId)).hasSize(before);
	}

	@Test
	void anUnknownCaseIs404() {
		JsonNode p = problem(sendPlain(chatRequestFor(999_999_999L, "Cześć")), 404);
		assertThat(p.get("detail").asString()).isEqualTo("Nie znaleziono sprawy");
	}

	@Test
	void aCaseStillProcessingIs409() {
		OrderRow order = singleItemOrder("completed", null);
		long caseId = createCase(complaintOn(order, "Telefon szybko się rozładowuje."), "phone-1.jpg");
		assertThat(caseStatus(caseId)).isEqualTo("PROCESSING");
		JsonNode p = problem(sendPlain(chatRequestFor(caseId, "Cześć")), 409);
		assertThat(p.get("detail").asString()).isEqualTo("Sprawa jest w trakcie przetwarzania");
		assertThat(savedMessages(caseId)).isEmpty();
	}

	@Test
	void aSecondMessageWhileAReplyStreamsIs409() throws Exception {
		long caseId = chatCase();
		Running a = startChat(caseId, "Opisz szczegółowo, punkt po punkcie, jak przebiegała analiza tej sprawy.");
		assertThat(a.firstEvent().await(60, TimeUnit.SECONDS)).isTrue();

		JsonNode p = problem(sendPlain(chatRequestFor(caseId, "Druga wiadomość")), 409);
		assertThat(p.get("detail").asString()).isEqualTo("Poczekaj na zakończenie odpowiedzi");

		ChatRun run = a.result().get(3, TimeUnit.MINUTES);
		assertThat(run.names().get(run.names().size() - 1)).isEqualTo("message");
		// the slot is released after the reply: a message is accepted again
		ChatRun again = chat(caseId, "Dziękuję, wystarczy.");
		assertThat(again.status()).isEqualTo(200);
		assertThat(again.names().get(again.names().size() - 1)).isEqualTo("message");
	}
}
