package pl.course.copilot.cases.submit;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import tools.jackson.databind.JsonNode;

/**
 * A real stage failure: with {@code app.timeouts.jev=1ms} the real Jev call cannot finish in time. IMAGE and RULES
 * succeed, JEV fails, the case is FAILED with the rule results saved and the next step "Wymaga weryfikacji".
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "app.timeouts.jev=1ms")
class StageFailureIT extends SubmitItSupport {

	@Test
	void jevTimeoutLeavesAFailedCaseWithRules() {
		OrderRow order = singleItemOrder("completed", null);
		Stream s = readAll(submitRequest(List.of(
				casePart(complaintOn(order, "Telefon bardzo szybko traci ładunek baterii i wyłącza się.")),
				imagePart("phone-1.jpg", "image/jpeg", example("phone-1.jpg")))));
		print("StageFailureIT", s);

		assertThat(s.names()).containsExactly("case", "stage", "stage", "stage", "stage", "stage", "stage", "done");
		JsonNode failed = s.events().get(6).tree(json);
		assertThat(failed.get("stage").asString()).isEqualTo("JEV");
		assertThat(failed.get("status").asString()).isEqualTo("FAILED");
		assertThat(failed.get("message").asString()).isEqualTo("Etap Model decyzyjny nie powiódł się");
		JsonNode done = s.events().get(7).tree(json);
		assertThat(done.get("status").asString()).isEqualTo("FAILED");
		assertThat(done.get("nextStep").asString()).isEqualTo("NEEDS_REVIEW");

		long caseId = s.events().get(0).tree(json).get("caseId").asLong();
		assertThat(caseStatus(caseId)).isEqualTo("FAILED");
		assertThat(jdbc.sql("SELECT failed_stage || '/' || next_step || '/' || (rules_json IS NOT NULL)"
				+ " || '/' || (judgments_json IS NULL) FROM cases WHERE id = :id").param("id", caseId)
				.query(String.class).single()).isEqualTo("JEV/NEEDS_REVIEW/1/1");
		List<RunRow> runs = runs(caseId);
		System.out.println("stage_runs: " + runs);
		assertThat(runs).extracting(RunRow::stage).containsExactly("IMAGE", "RULES", "JEV");
		assertThat(runs.get(2).status()).isEqualTo("FAILED");
		assertThat(runs.get(2).errorCode()).isNotBlank();
		assertThat(runs.get(2).errorMessage()).isNotBlank();
		assertThat(runs.get(0).status()).isEqualTo("COMPLETED");
		assertThat(jdbc.sql("SELECT count(*) FROM case_messages WHERE case_id = :id").param("id", caseId)
				.query(Long.class).single()).isZero();
	}
}
