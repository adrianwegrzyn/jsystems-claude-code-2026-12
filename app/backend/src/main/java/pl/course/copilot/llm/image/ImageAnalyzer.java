package pl.course.copilot.llm.image;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;

import com.openai.errors.OpenAIInvalidDataException;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.ErrorCode;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.config.AppProperties;
import pl.course.copilot.llm.LlmCallException;
import pl.course.copilot.llm.ModelRole;
import pl.course.copilot.llm.StageFailure;
import pl.course.copilot.llm.client.OpenRouterChatClient;
import pl.course.copilot.llm.client.StructuredResult;
import pl.course.copilot.llm.client.UserPart;
import pl.course.copilot.llm.prompt.PromptId;
import pl.course.copilot.llm.prompt.PromptLibrary;

/**
 * Stage IMAGE (ADR-002 section 3.2). The request is the scenario prompt plus the image only. Invalid output is
 * regenerated once when time remains; the whole stage is bounded by {@code app.timeouts.image}.
 */
@Component
public class ImageAnalyzer {

	static final String STAGE = "IMAGE";
	private static final Duration MIN_REMAINING_FOR_RETRY = Duration.ofSeconds(2);

	/** The built request, exposed so a unit test can assert TAC-002-02 without any network. */
	public record Request(String systemPrompt, List<UserPart> userParts) {
	}

	private final OpenRouterChatClient client;
	private final PromptLibrary prompts;
	private final AppProperties props;

	public ImageAnalyzer(OpenRouterChatClient client, PromptLibrary prompts, AppProperties props) {
		this.client = client;
		this.prompts = prompts;
		this.props = props;
	}

	public Request buildRequest(CaseType type, byte[] jpeg) {
		PromptId id = type == CaseType.RETURN ? PromptId.IMAGE_RETURN : PromptId.IMAGE_COMPLAINT;
		return new Request(prompts.template(id), List.of(UserPart.jpeg(jpeg)));
	}

	public ImageResult analyze(CaseType type, byte[] jpeg, String caseId) {
		Request request = buildRequest(type, jpeg);
		Instant end = Instant.now().plus(props.timeouts().image());
		long latency = 0;
		long prompt = 0;
		long completion = 0;
		Double cost = null;
		String model = null;
		StageFailure last = null;
		for (int attempt = 1; attempt <= 2; attempt++) {
			Duration remaining = Duration.between(Instant.now(), end);
			if (attempt > 1 && remaining.compareTo(MIN_REMAINING_FOR_RETRY) < 0) {
				break;
			}
			if (remaining.isNegative() || remaining.isZero()) {
				throw new StageFailure(ErrorCode.MODEL_TIMEOUT, "IMAGE deadline exhausted");
			}
			try {
				StructuredResult<? extends Object> result = type == CaseType.RETURN
						? client.structured(ModelRole.IMAGE, request.systemPrompt(), request.userParts(),
								ReturnImageOutput.class, remaining, STAGE, caseId)
						: client.structured(ModelRole.IMAGE, request.systemPrompt(), request.userParts(),
								ComplaintImageOutput.class, remaining, STAGE, caseId);
				latency += result.latencyMs();
				prompt += result.promptTokens();
				completion += result.completionTokens();
				if (result.cost() != null) {
					cost = (cost == null ? 0 : cost) + result.cost();
				}
				model = result.model();
				ImageDescription description = type == CaseType.RETURN
						? ((ReturnImageOutput) result.value()).toDescription()
						: ((ComplaintImageOutput) result.value()).toDescription();
				String problem = validate(type, description);
				if (problem == null) {
					return new ImageResult(description, model, latency, prompt, completion, cost, attempt);
				}
				last = new StageFailure(ErrorCode.MODEL_INVALID_OUTPUT, null, "Invalid IMAGE output: " + problem,
						null, null);
			}
			catch (LlmCallException e) {
				last = classify(e);
				if (last.code() != ErrorCode.MODEL_INVALID_OUTPUT) {
					throw last;
				}
			}
		}
		throw last;
	}

	/** Maps a client failure to a stage failure; unparsable or empty structured output counts as invalid output. */
	static StageFailure classify(LlmCallException e) {
		return switch (e.code()) {
			case "LLM_HTTP_ERROR" -> new StageFailure(ErrorCode.MODEL_HTTP_ERROR, e.httpStatus(), e.getMessage(),
					null, e);
			case "LLM_EMPTY_OUTPUT" -> new StageFailure(ErrorCode.MODEL_INVALID_OUTPUT, null, e.getMessage(), null, e);
			case "LLM_CALL_FAILED" -> e.getCause() instanceof OpenAIInvalidDataException
					? new StageFailure(ErrorCode.MODEL_INVALID_OUTPUT, null, "Output did not parse against the schema",
							null, e)
					: new StageFailure(ErrorCode.MODEL_TIMEOUT, null, e.getMessage(), null, e);
			default -> new StageFailure(ErrorCode.MODEL_HTTP_ERROR, e.httpStatus(), e.getMessage(), null, e);
		};
	}

	/** Returns the first problem found, or null when the description is valid for the scenario. */
	static String validate(CaseType type, ImageDescription d) {
		if (d == null) {
			return "no output";
		}
		if (d.deviceSeen() == null || d.deviceSeen().isBlank()) {
			return "deviceSeen is empty";
		}
		if (d.imageQuality() == null) {
			return "imageQuality is missing";
		}
		if (d.descriptionPl() == null || d.descriptionPl().isBlank()) {
			return "descriptionPl is empty";
		}
		if (type == CaseType.RETURN) {
			if (d.signsOfUse() == null || d.appearsComplete() == null || d.inOriginalBox() == null
					|| d.resellableAsNew() == null) {
				return "return fields are missing";
			}
		}
		else {
			if (d.plausibleCauses() == null || d.plausibleCauses().isEmpty()
					|| d.plausibleCauses().stream().anyMatch(c -> c == null || c.cause() == null)) {
				return "plausibleCauses are missing or invalid";
			}
		}
		return null;
	}
}
