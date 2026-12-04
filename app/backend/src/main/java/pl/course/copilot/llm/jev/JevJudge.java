package pl.course.copilot.llm.jev;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Component;

import pl.course.copilot.common.AppliedThresholds;
import pl.course.copilot.common.ErrorCode;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.config.AppProperties;
import pl.course.copilot.llm.LlmCallException;
import pl.course.copilot.llm.StageFailure;
import pl.course.copilot.llm.client.JevClient;
import pl.course.copilot.llm.client.JevRequest;
import pl.course.copilot.llm.client.JevResponse;
import tools.jackson.databind.json.JsonMapper;

/** Stage JEV (ADR-002 section 3.3): one Decisions call, fail-closed validation, bounded by {@code app.timeouts.jev}. */
@Component
public class JevJudge {

	static final String STAGE = "JEV";

	private final JevClient client;
	private final AppProperties props;
	private final JsonMapper mapper = JsonMapper.builder().build();

	public JevJudge(JevClient client, AppProperties props) {
		this.client = client;
		this.props = props;
	}

	/** {@code jpeg} may be null (request without the image part). */
	public JevResult judge(JevCaseSummary summary, byte[] jpeg, String caseId) {
		JevRequest request = JevRequestBuilder.build(props.jev().model(), summary, jpeg, caseId);
		long start = System.nanoTime();
		JevResponse response;
		try {
			response = client.decide(request, props.timeouts().jev(), STAGE, caseId);
		}
		catch (LlmCallException e) {
			throw switch (e.code()) {
				case "JEV_HTTP_ERROR" -> new StageFailure(ErrorCode.MODEL_HTTP_ERROR, e.httpStatus(), e.getMessage(),
						null, e);
				default -> new StageFailure(ErrorCode.MODEL_TIMEOUT, null, e.getMessage(), null, e);
			};
		}
		catch (RuntimeException e) {
			throw new StageFailure(ErrorCode.JEV_INVALID_ANSWER, null,
					"Jev response could not be parsed: " + e.getClass().getSimpleName(), null, e);
		}
		long latency = (System.nanoTime() - start) / 1_000_000;
		String raw = response.answers() == null ? null : mapper.writeValueAsString(response.answers());
		List<Judgment> judgments;
		try {
			judgments = JevAnswerValidator.validate(response.answers(), summary.j1Applicable(),
					props.jev().thresholds());
		}
		catch (StageFailure f) {
			throw new StageFailure(f.code(), null, f.getMessage(), raw, f);
		}
		AppProperties.Thresholds t = props.jev().thresholds();
		return new JevResult(judgments, new AppliedThresholds(t.j1(), t.j2(), t.j3(), t.j4(), Instant.now()), raw,
				response.model(), latency, response.usage());
	}
}
