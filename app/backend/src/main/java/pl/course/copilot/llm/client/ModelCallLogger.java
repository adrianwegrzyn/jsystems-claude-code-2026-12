package pl.course.copilot.llm.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** One log line per model call. Never the key, the Authorization header or image bytes. */
public class ModelCallLogger {

	private static final Logger LOG = LoggerFactory.getLogger("pl.course.copilot.llm.calls");

	public void log(String role, String model, String stage, String caseId, long latencyMs, int httpStatus,
			Long promptTokens, Long completionTokens, Double cost) {
		LOG.info("model-call role={} model={} stage={} case={} latencyMs={} status={} promptTokens={} "
				+ "completionTokens={} cost={}", role, model, stage, caseId, latencyMs, httpStatus, promptTokens,
				completionTokens, cost);
	}
}
