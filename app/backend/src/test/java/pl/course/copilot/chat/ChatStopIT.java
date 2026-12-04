package pl.course.copilot.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.cases.persistence.ChatMessage;
import pl.course.copilot.cases.persistence.MessageRole;
import pl.course.copilot.cases.persistence.MessageStatus;

/** ADR-002 section 3.7 "Stop", AC-35: closing the stream after the first delta saves the partial reply as stopped. */
class ChatStopIT extends ChatItSupport {

	@Test
	void closingTheStreamAfterTheFirstDeltaSavesThePartialReplyAsStopped() throws InterruptedException {
		long caseId = chatCase();
		int before = savedMessages(caseId).size();
		String question = "Opisz szczegółowo, punkt po punkcie, jak przebiegała analiza tej sprawy i co powinien zrobić konsultant.";

		ChatEvent first = readChatUntilThenClose(chatRequestFor(caseId, question), "delta");
		assertThat(first.data()).contains("text");

		ChatMessage reply = awaitReply(caseId, before + 2, Duration.ofSeconds(60));
		System.out.println("CHAT-IT stopped row: id=" + reply.id() + " role=" + reply.role() + " status="
				+ reply.status() + " contentChars=" + reply.content().length() + " firstTokenMs="
				+ reply.firstTokenMs() + " content=" + reply.content().replace('\n', ' '));
		assertThat(reply.role()).isEqualTo(MessageRole.ASSISTANT);
		assertThat(reply.status()).isEqualTo(MessageStatus.STOPPED);
		assertThat(reply.content()).isNotBlank();
		assertThat(savedMessages(caseId).get(before).role()).isEqualTo(MessageRole.USER);
		assertThat(savedMessages(caseId).get(before).content()).isEqualTo(question);
	}

	private ChatMessage awaitReply(long caseId, int expectedCount, Duration max) throws InterruptedException {
		long end = System.nanoTime() + max.toNanos();
		while (System.nanoTime() < end) {
			List<ChatMessage> m = savedMessages(caseId);
			if (m.size() >= expectedCount) {
				return m.get(expectedCount - 1);
			}
			Thread.sleep(300);
		}
		throw new AssertionError("The reply row did not appear within " + max);
	}
}
