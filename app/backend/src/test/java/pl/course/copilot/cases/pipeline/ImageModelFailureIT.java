package pl.course.copilot.cases.pipeline;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.cases.submit.SubmitItSupport;
import pl.course.copilot.common.Stage;
import pl.course.copilot.config.AppProperties;
import pl.course.copilot.llm.client.ModelCallLogger;
import pl.course.copilot.llm.client.OpenRouterChatClient;
import pl.course.copilot.llm.image.ImageAnalyzer;
import pl.course.copilot.llm.jev.JevJudge;
import pl.course.copilot.llm.prompt.PromptLibrary;

/**
 * Component level (the startup preflight rejects an invalid model id in a full context): an IMAGE analyzer whose model
 * id does not exist gets the real 4xx from OpenRouter. IMAGE fails, RULES still runs and saves, JEV and AGENT do not.
 */
class ImageModelFailureIT extends SubmitItSupport {

	@Test
	void invalidImageModelFailsImageButRulesAreStillSaved() {
		AppProperties bad = propsWith(null, "nonexistent-vendor/no-such-model-t15");
		ImageAnalyzer broken = new ImageAnalyzer(new OpenRouterChatClient(bad, new ModelCallLogger()),
				new PromptLibrary(), bad);
		OrderRow order = singleItemOrder("completed", null);
		long caseId = createCase(complaintOn(order, "Telefon bardzo szybko traci ładunek baterii i wyłącza się."),
				"phone-1.jpg");

		pipeline(broken, new JevJudge(jevClient, props)).run(caseId, Stage.IMAGE, StageEventSink.detached());

		List<RunRow> runs = runs(caseId);
		System.out.println("IMAGE-FAILURE stage_runs: " + runs);
		assertThat(runs).extracting(r -> r.stage() + ":" + r.status()).containsExactly("IMAGE:FAILED",
				"RULES:COMPLETED");
		assertThat(runs.get(0).errorCode()).isEqualTo("MODEL_HTTP_ERROR");
		assertThat(jdbc.sql("SELECT http_status FROM stage_runs WHERE case_id = :id AND stage = 'IMAGE'")
				.param("id", caseId).query(Integer.class).single()).isBetween(400, 499);
		assertThat(jdbc.sql("SELECT status || '/' || failed_stage || '/' || next_step || '/' || (rules_json IS NOT NULL)"
				+ " FROM cases WHERE id = :id").param("id", caseId).query(String.class).single())
				.isEqualTo("FAILED/IMAGE/NEEDS_REVIEW/1");
	}
}
