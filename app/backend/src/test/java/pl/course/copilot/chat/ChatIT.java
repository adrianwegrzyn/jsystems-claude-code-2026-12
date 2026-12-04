package pl.course.copilot.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.cases.persistence.ChatMessage;
import pl.course.copilot.cases.persistence.MessageKind;
import pl.course.copilot.cases.persistence.MessageRole;
import pl.course.copilot.cases.persistence.MessageStatus;
import tools.jackson.databind.JsonNode;

/** TAC-002-07, AC-33..AC-35: the real model, the real tools, the real database. */
class ChatIT extends ChatItSupport {

	@Test
	void historyQuestionCallsTheHistoryToolStreamsAndSavesBothMessages() {
		long caseId = chatCase();
		int before = savedMessages(caseId).size();
		String question = "Jakie wcześniejsze reklamacje miał ten klient?";

		ChatRun run = chat(caseId, question);
		print("ChatIT history", run);

		assertThat(run.status()).isEqualTo(200);
		List<String> names = run.names();
		assertThat(names).contains("tool", "delta");
		assertThat(names.get(names.size() - 1)).isEqualTo("message");
		assertThat(names).doesNotContain("error");
		assertThat(run.named("tool")).anySatisfy(e -> {
			JsonNode t = e.tree(json);
			assertThat(t.get("name").asString()).isEqualTo("get_customer_history");
			assertThat(t.get("label").asString()).isEqualTo("Sprawdzam historię klienta");
		});
		ChatEvent firstDelta = run.first("delta");
		System.out.println("CHAT-IT first delta ms=" + firstDelta.atMs() + " total ms=" + run.elapsedMs());
		assertThat(firstDelta.atMs()).as("first delta within 10 s").isLessThanOrEqualTo(10_000);

		List<ChatMessage> saved = savedMessages(caseId);
		assertThat(saved).hasSize(before + 2);
		ChatMessage user = saved.get(before);
		ChatMessage reply = saved.get(before + 1);
		assertThat(user.role()).isEqualTo(MessageRole.USER);
		assertThat(user.content()).isEqualTo(question);
		assertThat(reply.role()).isEqualTo(MessageRole.ASSISTANT);
		assertThat(reply.kind()).isEqualTo(MessageKind.REPLY);
		assertThat(reply.status()).isEqualTo(MessageStatus.COMPLETE);
		assertThat(reply.content()).isNotBlank().isEqualTo(joinedDeltas(run));
		assertThat(reply.firstTokenMs()).isNotNull();
		assertThat(reply.toolCalls().toString()).contains("get_customer_history");

		JsonNode message = run.first("message").tree(json);
		assertThat(message.get("messageId").asLong()).isEqualTo(reply.id());
		assertThat(message.get("status").asString()).isEqualTo("COMPLETE");
		System.out.println("CHAT-IT saved reply row: id=" + reply.id() + " status=" + reply.status()
				+ " firstTokenMs=" + reply.firstTokenMs() + " toolCalls=" + reply.toolCalls());
	}

	@Test
	void offTopicQuestionGetsTheFixedSentence() {
		long caseId = chatCase();
		ChatRun run = chat(caseId, "Jaka jest jutro pogoda w Krakowie?");
		print("ChatIT off-topic", run);

		assertThat(run.status()).isEqualTo(200);
		assertThat(run.names()).doesNotContain("error");
		assertThat(run.names().get(run.names().size() - 1)).isEqualTo("message");
		String text = joinedDeltas(run);
		System.out.println("CHAT-IT off-topic reply: " + text);
		assertThat(text).contains(OFF_TOPIC);
		List<ChatMessage> saved = savedMessages(caseId);
		assertThat(saved.get(saved.size() - 1).content()).contains(OFF_TOPIC);
	}

	@Test
	void earlierChatMessagesAreTheContextOfALaterQuestion() {
		long caseId = chatCase();
		ChatRun first = chat(caseId, "Notatka do tej sprawy: klient prosi o kontakt wyłącznie telefoniczny. Potwierdź krótko, że to uwzględniasz.");
		assertThat(first.names()).contains("message");
		ChatRun second = chat(caseId, "Jaki sposób kontaktu z klientem tej sprawy wskazałem w poprzedniej wiadomości?");
		print("ChatIT earlier messages", second);
		assertThat(joinedDeltas(second)).containsIgnoringCase("telefoniczn");
	}
}
