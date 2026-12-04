package pl.course.copilot.chat;

import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.openai.models.chat.completions.ChatCompletion;
import com.openai.models.chat.completions.ChatCompletionAssistantMessageParam;
import com.openai.models.chat.completions.ChatCompletionChunk;
import com.openai.models.chat.completions.ChatCompletionMessageParam;
import com.openai.models.chat.completions.ChatCompletionMessageFunctionToolCall;
import com.openai.models.chat.completions.ChatCompletionMessageToolCall;
import com.openai.models.chat.completions.ChatCompletionSystemMessageParam;
import com.openai.models.chat.completions.ChatCompletionToolMessageParam;
import com.openai.models.chat.completions.ChatCompletionUserMessageParam;

import pl.course.copilot.cases.persistence.CaseRecord;
import pl.course.copilot.cases.persistence.CaseRepository;
import pl.course.copilot.cases.persistence.ChatMessage;
import pl.course.copilot.cases.persistence.ChatMessageRepository;
import pl.course.copilot.cases.persistence.MessageKind;
import pl.course.copilot.cases.persistence.MessageRole;
import pl.course.copilot.cases.persistence.MessageStatus;
import pl.course.copilot.cases.persistence.NewChatMessage;
import pl.course.copilot.cases.validation.CaseSubmissionForm;
import pl.course.copilot.common.ApiException;
import pl.course.copilot.common.ErrorCode;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.config.AppProperties;
import pl.course.copilot.llm.LlmCallException;
import pl.course.copilot.llm.ModelRole;
import pl.course.copilot.llm.agent.AgentCaseInput;
import pl.course.copilot.llm.agent.DossierBuilder;
import pl.course.copilot.llm.client.OpenRouterChatClient;
import pl.course.copilot.llm.guard.NumberGuard;
import pl.course.copilot.llm.guard.NumberMismatch;
import pl.course.copilot.llm.prompt.PromptId;
import pl.course.copilot.llm.prompt.PromptLibrary;
import pl.course.copilot.sampledata.HistoryEntry;
import pl.course.copilot.sampledata.OrderLookupResponse;
import pl.course.copilot.sampledata.OrderLookupService;
import pl.course.copilot.sampledata.SampleDataRepository;
import tools.jackson.databind.json.JsonMapper;

/**
 * One streamed chat reply about a case (ADR-002 section 3.7). The context is the system prompt, the same dossier as
 * stage AGENT, and every stored message of the case in order. The loop is written by hand: stream, forward text deltas,
 * run the read-only tools of a tool turn and stream again, at most {@value #MAX_TOOL_ROUNDS} tool rounds and then one
 * request without tools. A client that went away stops the model stream and the partial text is saved as
 * {@code STOPPED}; a model error is saved as {@code FAILED} with an {@code error} event.
 *
 * <p>The assistant row is written once, when the reply has ended: {@link MessageStatus} has no "streaming" state, and a
 * row that is rewritten afterwards would be visible to {@code GET /api/cases/{id}} in a state nobody can render.
 */
@Service
public class CaseChatService {

	static final String FAILURE_TEXT = "Nie udało się uzyskać odpowiedzi";
	static final int MAX_TOOL_ROUNDS = 4;

	private static final Logger log = LoggerFactory.getLogger(CaseChatService.class);

	private final CaseRepository cases;
	private final ChatMessageRepository messages;
	private final SampleDataRepository sampleData;
	private final OrderLookupService orders;
	private final ChatTools tools;
	private final OpenRouterChatClient client;
	private final PromptLibrary prompts;
	private final NumberGuard numberGuard;
	private final AppProperties props;
	private final JsonMapper mapper;

	public CaseChatService(CaseRepository cases, ChatMessageRepository messages, SampleDataRepository sampleData,
			OrderLookupService orders, ChatTools tools, OpenRouterChatClient client, PromptLibrary prompts,
			NumberGuard numberGuard, AppProperties props, JsonMapper mapper) {
		this.cases = cases;
		this.messages = messages;
		this.sampleData = sampleData;
		this.orders = orders;
		this.tools = tools;
		this.client = client;
		this.prompts = prompts;
		this.numberGuard = numberGuard;
		this.props = props;
		this.mapper = mapper;
	}

	/** State shared between the chunk handler and the loop of one reply. */
	private static final class Turn {
		final StringBuilder text = new StringBuilder();
		final long startNanos = System.nanoTime();
		Long firstTokenMs;
		boolean clientGone;
		boolean separatorPending;
	}

	/** Saves the user message, streams the reply to {@code sink} and saves it. Never throws for model problems. */
	public void reply(long caseId, String content, ChatSink sink) {
		CaseRecord c = cases.find(caseId).orElseThrow(
				() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Nie znaleziono sprawy"));
		List<ChatCompletionMessageParam> convo = context(c);
		messages.append(caseId, new NewChatMessage(MessageRole.USER, MessageKind.REPLY, content,
				MessageStatus.COMPLETE, null, null));
		convo.add(ChatCompletionMessageParam.ofUser(ChatCompletionUserMessageParam.builder().content(content).build()));

		Turn turn = new Turn();
		List<Map<String, Object>> toolLog = new ArrayList<>();
		ChatTools.CaseScope scope = new ChatTools.CaseScope(caseId, c.orderId());
		Instant end = Instant.now().plus(props.timeouts().chatTotal());
		int toolRounds = 0;
		try {
			while (true) {
				Duration remaining = Duration.between(Instant.now(), end);
				if (remaining.isNegative() || remaining.isZero()) {
					throw new LlmCallException("MODEL_TIMEOUT", 0, "The chat reply exceeded the total time limit", null);
				}
				boolean withTools = toolRounds < MAX_TOOL_ROUNDS;
				turn.separatorPending = turn.text.length() > 0 && !turn.text.toString().endsWith("\n\n");
				OpenRouterChatClient.ChatStreamResult result = client.streamChat(ModelRole.CHAT, String.valueOf(caseId),
						convo, withTools ? ChatTools.definitions() : List.of(), remaining,
						chunk -> onChunk(chunk, turn, sink, end));
				if (result.stopped()) {
					saveStopped(caseId, turn, toolLog);
					return;
				}
				ChatCompletion.Choice choice = result.completion().choices().stream().findFirst().orElseThrow(
						() -> new LlmCallException("LLM_EMPTY_OUTPUT", 200, "The model returned no choice", null));
				List<ChatCompletionMessageFunctionToolCall> calls = choice.message().toolCalls().orElse(List.of())
						.stream().filter(ChatCompletionMessageToolCall::isFunction)
						.map(ChatCompletionMessageToolCall::asFunction).toList();
				if (withTools && !calls.isEmpty()) {
					toolRounds++;
					if (!runToolRound(choice, calls, convo, scope, toolLog, sink)) {
						saveStopped(caseId, turn, toolLog);
						return;
					}
					continue;
				}
				if (turn.text.toString().isBlank()) {
					throw new LlmCallException("LLM_EMPTY_OUTPUT", 200, "The model returned no text", null);
				}
				break;
			}
			complete(c, caseId, turn, toolLog, sink);
		}
		catch (RuntimeException e) {
			fail(caseId, turn, toolLog, sink, e);
		}
	}

	// ---- the loop ----

	/** Forwards the text of one chunk; false asks the client to stop the stream (the SSE client is gone). */
	private boolean onChunk(ChatCompletionChunk chunk, Turn turn, ChatSink sink, Instant end) {
		if (Instant.now().isAfter(end)) {
			throw new LlmCallException("MODEL_TIMEOUT", 0, "The chat reply exceeded the total time limit", null);
		}
		for (ChatCompletionChunk.Choice choice : chunk.choices()) {
			String piece = choice.delta().content().orElse("");
			if (piece.isEmpty()) {
				continue;
			}
			if (turn.firstTokenMs == null) {
				turn.firstTokenMs = (System.nanoTime() - turn.startNanos) / 1_000_000;
			}
			String out = piece;
			if (turn.separatorPending) {
				out = "\n\n" + piece;
				turn.separatorPending = false;
			}
			turn.text.append(out);
			if (!sink.delta(out)) {
				turn.clientGone = true;
				return false;
			}
		}
		return true;
	}

	/** Sends a {@code tool} event per call, runs the call and appends the results; false when the client is gone. */
	private boolean runToolRound(ChatCompletion.Choice choice, List<ChatCompletionMessageFunctionToolCall> calls,
			List<ChatCompletionMessageParam> convo, ChatTools.CaseScope scope, List<Map<String, Object>> toolLog,
			ChatSink sink) {
		ChatCompletionAssistantMessageParam.Builder assistant = ChatCompletionAssistantMessageParam.builder();
		choice.message().content().filter(t -> !t.isEmpty()).ifPresent(assistant::content);
		for (ChatCompletionMessageFunctionToolCall call : calls) {
			assistant.addToolCall(call);
		}
		convo.add(ChatCompletionMessageParam.ofAssistant(assistant.build()));

		for (ChatCompletionMessageFunctionToolCall call : calls) {
			String name = call.function().name();
			String arguments = call.function().arguments();
			if (!sink.tool(name, ChatTools.label(name))) {
				return false;
			}
			String result = tools.execute(scope, name, arguments);
			Map<String, Object> entry = new LinkedHashMap<>();
			entry.put("name", name);
			entry.put("arguments", arguments);
			toolLog.add(entry);
			convo.add(ChatCompletionMessageParam.ofTool(
					ChatCompletionToolMessageParam.builder().toolCallId(call.id()).content(result).build()));
		}
		return true;
	}

	// ---- endings ----

	private void complete(CaseRecord c, long caseId, Turn turn, List<Map<String, Object>> toolLog, ChatSink sink) {
		String text = turn.text.toString();
		List<NumberMismatch> mismatches = numberGuard.check(text, c.rules() == null ? List.of() : c.rules(),
				LocalDate.parse(c.businessDate()));
		String suffix = NumberNotes.suffix(text, mismatches);
		if (!suffix.isEmpty()) {
			sink.delta(suffix);
		}
		logFirstToken(caseId, turn);
		ChatMessage saved = messages.append(caseId, new NewChatMessage(MessageRole.ASSISTANT, MessageKind.REPLY,
				text + suffix, MessageStatus.COMPLETE, toolLog.isEmpty() ? null : toolLog, turn.firstTokenMs));
		sink.message(saved.id(), MessageStatus.COMPLETE);
	}

	private void saveStopped(long caseId, Turn turn, List<Map<String, Object>> toolLog) {
		logFirstToken(caseId, turn);
		try {
			messages.append(caseId, new NewChatMessage(MessageRole.ASSISTANT, MessageKind.REPLY, turn.text.toString(),
					MessageStatus.STOPPED, toolLog.isEmpty() ? null : toolLog, turn.firstTokenMs));
			log.info("Case {}: the client went away, the partial reply ({} characters) is saved as stopped", caseId,
					turn.text.length());
		}
		catch (RuntimeException e) {
			log.error("Case {}: the stopped reply could not be saved", caseId, e);
		}
	}

	private void fail(long caseId, Turn turn, List<Map<String, Object>> toolLog, ChatSink sink, RuntimeException e) {
		log.warn("Case {}: the chat reply failed: {}", caseId, e.toString());
		try {
			messages.append(caseId, new NewChatMessage(MessageRole.ASSISTANT, MessageKind.REPLY, turn.text.toString(),
					MessageStatus.FAILED, toolLog.isEmpty() ? null : toolLog, turn.firstTokenMs));
		}
		catch (RuntimeException saveError) {
			log.error("Case {}: the failed reply could not be saved", caseId, saveError);
		}
		if (!turn.clientGone) {
			sink.error(errorCode(e), FAILURE_TEXT);
		}
	}

	private static String errorCode(RuntimeException e) {
		if (e instanceof LlmCallException l) {
			if ("MODEL_TIMEOUT".equals(l.code())) {
				return ErrorCode.MODEL_TIMEOUT.code();
			}
			for (Throwable t = l.getCause(); t != null; t = t.getCause()) {
				if (t instanceof SocketTimeoutException || t instanceof InterruptedIOException) {
					return ErrorCode.MODEL_TIMEOUT.code();
				}
			}
			return ErrorCode.MODEL_HTTP_ERROR.code();
		}
		return ErrorCode.INTERNAL.code();
	}

	private void logFirstToken(long caseId, Turn turn) {
		if (turn.firstTokenMs == null) {
			return;
		}
		long target = props.timeouts().chatFirstToken().toMillis();
		if (turn.firstTokenMs > target) {
			log.warn("chat-first-token case={} ms={} target={} (over the target)", caseId, turn.firstTokenMs, target);
		}
		else {
			log.info("chat-first-token case={} ms={} target={}", caseId, turn.firstTokenMs, target);
		}
	}

	// ---- the context of a request ----

	/** System prompt, dossier, then every stored message of the case in order (AC-34). */
	private List<ChatCompletionMessageParam> context(CaseRecord c) {
		List<ChatCompletionMessageParam> convo = new ArrayList<>();
		String system = prompts.fill(PromptId.CHAT, Map.of("policy", prompts.policy(c.caseType())));
		convo.add(ChatCompletionMessageParam
				.ofSystem(ChatCompletionSystemMessageParam.builder().content(system).build()));
		convo.add(ChatCompletionMessageParam
				.ofUser(ChatCompletionUserMessageParam.builder().content(dossier(c)).build()));
		for (ChatMessage m : messages.list(c.id())) {
			if (m.content() == null || m.content().isBlank()) {
				continue;
			}
			if (m.role() == MessageRole.USER) {
				convo.add(ChatCompletionMessageParam
						.ofUser(ChatCompletionUserMessageParam.builder().content(m.content()).build()));
			}
			else {
				convo.add(ChatCompletionMessageParam
						.ofAssistant(ChatCompletionAssistantMessageParam.builder().content(m.content()).build()));
			}
		}
		return convo;
	}

	/** The same dossier as stage AGENT, rebuilt from the stored case. */
	private String dossier(CaseRecord c) {
		CaseSubmissionForm form = mapper.treeToValue(c.form(), CaseSubmissionForm.class);
		OrderLookupResponse.OrderSummary order = c.orderId() == null ? null : orders.summary(c.orderId()).orElse(null);
		List<HistoryEntry> history = c.customerId() == null ? List.of()
				: sampleData.findCustomerHistory(c.customerId(), c.id());
		Proposal proposal = c.proposal() != null ? c.proposal()
				: new Proposal(null, NextStep.NEEDS_REVIEW, "NO_PROPOSAL", "Brak propozycji kodu", false, List.of(),
						List.of(), false, false, false);
		return DossierBuilder.build(new AgentCaseInput(String.valueOf(c.id()), c.caseType(), c.reasonCategory(),
				form.orderNumber(), form.modelName(), form.description(), c.orderVerification(), order,
				c.imageDescription(), c.rules() == null ? List.of() : c.rules(),
				c.judgments() == null ? List.of() : c.judgments(), proposal, history,
				LocalDate.parse(c.businessDate())));
	}
}
