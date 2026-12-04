package pl.course.copilot.llm.agent;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.openai.errors.OpenAIInvalidDataException;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.ErrorCode;
import pl.course.copilot.config.AppProperties;
import pl.course.copilot.decision.DecisionPrecedence;
import pl.course.copilot.llm.LlmCallException;
import pl.course.copilot.llm.ModelRole;
import pl.course.copilot.llm.StageFailure;
import pl.course.copilot.llm.client.OpenRouterChatClient;
import pl.course.copilot.llm.client.StructuredResult;
import pl.course.copilot.llm.client.UserPart;
import pl.course.copilot.llm.guard.MessageAssembler;
import pl.course.copilot.llm.guard.NumberGuard;
import pl.course.copilot.llm.guard.NumberMismatch;
import pl.course.copilot.llm.prompt.PromptId;
import pl.course.copilot.llm.prompt.PromptLibrary;

/**
 * Stage AGENT (ADR-002 section 3.4): one structured call, validation and number guard with one corrective
 * regeneration, then the agent's reading is applied and the message is assembled by code. The whole stage is bounded
 * by {@code app.timeouts.agent}.
 */
@Component
public class DecisionAgent {

	static final String STAGE = "AGENT";
	private static final Duration MIN_REMAINING_FOR_RETRY = Duration.ofSeconds(2);

	private final OpenRouterChatClient client;
	private final PromptLibrary prompts;
	private final AppProperties props;
	private final NumberGuard numberGuard;
	private final AgentPostProcess post;

	public DecisionAgent(OpenRouterChatClient client, PromptLibrary prompts, AppProperties props,
			NumberGuard numberGuard, MessageAssembler assembler, DecisionPrecedence precedence) {
		this.client = client;
		this.prompts = prompts;
		this.props = props;
		this.numberGuard = numberGuard;
		this.post = new AgentPostProcess(assembler, precedence);
	}

	public AgentResult run(AgentCaseInput in) {
		PromptId id = in.caseType() == CaseType.RETURN ? PromptId.AGENT_RETURN : PromptId.AGENT_COMPLAINT;
		String system = prompts.fill(id, Map.of("policy", prompts.policy(in.caseType())));
		String dossier = DossierBuilder.build(in);
		Instant end = Instant.now().plus(props.timeouts().agent());

		long latency = 0;
		long prompt = 0;
		long completion = 0;
		Double cost = null;
		String model = null;
		List<String> problems = List.of();
		StageFailure last = null;

		for (int attempt = 1; attempt <= 2; attempt++) {
			Duration remaining = Duration.between(Instant.now(), end);
			if (attempt > 1 && remaining.compareTo(MIN_REMAINING_FOR_RETRY) < 0) {
				break;
			}
			if (remaining.isNegative() || remaining.isZero()) {
				throw new StageFailure(ErrorCode.MODEL_TIMEOUT, "AGENT deadline exhausted");
			}
			List<UserPart> parts = new ArrayList<>();
			parts.add(UserPart.text(dossier));
			if (attempt > 1) {
				parts.add(UserPart.text(corrective(problems)));
			}
			try {
				StructuredResult<AgentOutput> result = client.structured(ModelRole.AGENT, system, parts,
						AgentOutput.class, remaining, STAGE, in.caseId());
				latency += result.latencyMs();
				prompt += result.promptTokens();
				completion += result.completionTokens();
				if (result.cost() != null) {
					cost = (cost == null ? 0 : cost) + result.cost();
				}
				model = result.model();
				AgentOutput out = result.value();

				List<String> invalid = post.validate(in, out);
				List<NumberMismatch> mismatches = invalid.contains("brak odpowiedzi") ? List.of() : guard(in, out);
				if (invalid.isEmpty() && mismatches.isEmpty()) {
					AgentPostProcess.Finished f = post.finish(in, out);
					return new AgentResult(f.messageMarkdown(), out, f.finalProposal(), f.injectionDetected(), model,
							latency, prompt, completion, cost, attempt);
				}
				List<String> found = new ArrayList<>(invalid);
				mismatches.forEach(m -> found.add(m.toNotePl()));
				problems = found;
				last = invalid.isEmpty()
						? new StageFailure(ErrorCode.NUMBER_MISMATCH, null,
								"Number guard: " + String.join(" ", problems), null, null)
						: new StageFailure(ErrorCode.MODEL_INVALID_OUTPUT, null,
								"Invalid AGENT output: " + String.join("; ", problems), null, null);
			}
			catch (LlmCallException e) {
				last = classify(e);
				if (last.code() != ErrorCode.MODEL_INVALID_OUTPUT) {
					throw last;
				}
				problems = List.of("poprzednia odpowiedź nie spełniała schematu wyniku");
			}
		}
		throw last;
	}

	private List<NumberMismatch> guard(AgentCaseInput in, AgentOutput out) {
		List<NumberMismatch> all = new ArrayList<>();
		List<String> texts = new ArrayList<>();
		texts.add(out.justificationPl());
		texts.add(out.nextStepInstructionsPl());
		texts.add(out.disagreementPl());
		if (out.customerQuestionsPl() != null) {
			texts.addAll(out.customerQuestionsPl());
		}
		for (String t : texts) {
			all.addAll(numberGuard.check(t, in.rules(), in.businessDate()));
		}
		return all;
	}

	static String corrective(List<String> problems) {
		StringBuilder sb = new StringBuilder(
				"Poprzednia odpowiedź zawierała błędy. Wygeneruj pełny wynik ponownie i popraw je.\n");
		problems.forEach(p -> sb.append("- ").append(p).append('\n'));
		sb.append("Używaj wyłącznie liczb dni, miesięcy i dat, które występują w danych reguł lub w dacie biznesowej.");
		return sb.toString();
	}

	/** Maps a client failure to a stage failure, the same way as the IMAGE stage. */
	static StageFailure classify(LlmCallException e) {
		return switch (e.code()) {
			case "LLM_HTTP_ERROR" -> new StageFailure(ErrorCode.MODEL_HTTP_ERROR, e.httpStatus(), e.getMessage(), null,
					e);
			case "LLM_EMPTY_OUTPUT" -> new StageFailure(ErrorCode.MODEL_INVALID_OUTPUT, null, e.getMessage(), null, e);
			case "LLM_CALL_FAILED" -> e.getCause() instanceof OpenAIInvalidDataException
					? new StageFailure(ErrorCode.MODEL_INVALID_OUTPUT, null, "Output did not parse against the schema",
							null, e)
					: new StageFailure(ErrorCode.MODEL_TIMEOUT, null, e.getMessage(), null, e);
			default -> new StageFailure(ErrorCode.MODEL_HTTP_ERROR, e.httpStatus(), e.getMessage(), null, e);
		};
	}
}
