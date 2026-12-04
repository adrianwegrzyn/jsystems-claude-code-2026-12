package pl.course.copilot.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import pl.course.copilot.cases.persistence.ChatMessage;
import pl.course.copilot.cases.persistence.MessageStatus;
import pl.course.copilot.config.AppProperties;
import pl.course.copilot.llm.client.ModelCallLogger;
import pl.course.copilot.llm.client.OpenRouterChatClient;
import pl.course.copilot.llm.guard.NumberGuard;
import pl.course.copilot.llm.prompt.PromptLibrary;

/**
 * A model failure for real: the chat role is pointed at a model id that does not exist, so OpenRouter answers with an
 * HTTP error. Nothing is stubbed; the reply must be saved as failed and the sink must get the error event.
 */
class ChatFailureIT extends ChatItSupport {

	@Autowired
	private PromptLibrary prompts;

	@Autowired
	private NumberGuard numberGuard;

	/** Records what the service sends. */
	private static final class Recorder implements ChatSink {
		final List<String> events = new ArrayList<>();
		String errorCode;
		String errorMessage;

		@Override
		public boolean tool(String name, String label) {
			events.add("tool");
			return true;
		}

		@Override
		public boolean delta(String text) {
			events.add("delta");
			return true;
		}

		@Override
		public void message(long messageId, MessageStatus status) {
			events.add("message");
		}

		@Override
		public void error(String code, String messagePl) {
			events.add("error");
			errorCode = code;
			errorMessage = messagePl;
		}
	}

	@Test
	void aModelErrorSendsTheErrorEventAndSavesTheReplyAsFailed() {
		long caseId = chatCase();
		AppProperties.Models m = props.models();
		AppProperties broken = new AppProperties(props.businessDate(), props.limits(), props.image(), props.jev(),
				props.timeouts(),
				new AppProperties.Models(m.image(), "no-such-vendor/no-such-model-t16", m.analytics(),
						m.imageReasoningEffort(), m.agentReasoningEffort(), m.chatReasoningEffort(),
						m.analyticsReasoningEffort()),
				props.openrouter(), props.analytics(), props.features(), props.db(), props.sampleData());
		CaseChatService service = new CaseChatService(cases, messages, sampleData, orderLookup, chatTools,
				new OpenRouterChatClient(broken, new ModelCallLogger()), prompts, numberGuard, broken, json);
		int before = savedMessages(caseId).size();

		Recorder sink = new Recorder();
		service.reply(caseId, "Co jest przyczyną propozycji?", sink);

		System.out.println("CHAT-FAILURE-IT events=" + sink.events + " error=" + sink.errorCode + " / "
				+ sink.errorMessage);
		assertThat(sink.events).containsExactly("error");
		assertThat(sink.errorMessage).isEqualTo(ERROR_TEXT);
		List<ChatMessage> saved = savedMessages(caseId);
		assertThat(saved).hasSize(before + 2);
		assertThat(saved.get(before).content()).isEqualTo("Co jest przyczyną propozycji?");
		assertThat(saved.get(before + 1).status()).isEqualTo(MessageStatus.FAILED);
	}
}
