package pl.course.copilot.cases.submit;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

/** TAC-001-01 with the real stack: phone-1.jpg, a valid complaint on a real order, real OpenRouter and Jev. */
class SubmitStreamIT extends SubmitItSupport {

	@Test
	void validComplaintStreamsAllStagesThenDone() {
		OrderRow order = singleItemOrder("completed", null);
		Stream s = readAll(submitRequest(List.of(
				casePart(complaintOn(order, "Telefon bardzo szybko traci ładunek baterii i wyłącza się.")),
				imagePart("phone-1.jpg", "image/jpeg", example("phone-1.jpg")))));
		print("SubmitStreamIT", s);
		System.out.println("SUBMIT-IT latency total ms=" + s.elapsedMs());

		assertThat(s.status()).as(s.body()).isEqualTo(200);
		List<String> expected = new ArrayList<>();
		expected.add("case");
		for (int i = 0; i < 4; i++) {
			expected.add("stage");
			expected.add("stage");
		}
		expected.add("done");
		assertThat(s.names()).isEqualTo(expected);

		long caseId = s.events().get(0).tree(json).get("caseId").asLong();
		List<String> stages = List.of("IMAGE", "RULES", "JEV", "AGENT");
		for (int i = 0; i < 4; i++) {
			JsonNode started = s.events().get(1 + 2 * i).tree(json);
			JsonNode completed = s.events().get(2 + 2 * i).tree(json);
			assertThat(started.get("stage").asString()).isEqualTo(stages.get(i));
			assertThat(started.get("status").asString()).isEqualTo("STARTED");
			assertThat(started.get("label").asString()).isNotBlank();
			assertThat(completed.get("stage").asString()).isEqualTo(stages.get(i));
			assertThat(completed.get("status").asString()).isEqualTo("COMPLETED");
		}
		JsonNode done = s.events().get(s.events().size() - 1).tree(json);
		assertThat(done.get("caseId").asLong()).isEqualTo(caseId);
		assertThat(done.get("status").asString()).isEqualTo("AWAITING_DECISION");
		assertThat(done.get("nextStep").asString()).isIn("READY", "NEEDS_REVIEW", "ASK_CUSTOMER");

		assertThat(caseStatus(caseId)).isEqualTo("AWAITING_DECISION");
		List<RunRow> runs = runs(caseId);
		System.out.println("stage_runs: " + runs);
		assertThat(runs).extracting(RunRow::stage).containsExactly("IMAGE", "RULES", "JEV", "AGENT");
		assertThat(runs).allSatisfy(r -> {
			assertThat(r.attempt()).isEqualTo(1);
			assertThat(r.status()).isEqualTo("COMPLETED");
		});
		assertThat(runs.get(0).model()).isNotBlank();
		assertThat(runs.get(2).model()).isNotBlank();
		assertThat(runs.get(3).model()).isNotBlank();

		assertThat(jdbc.sql("SELECT rules_json IS NOT NULL AND judgments_json IS NOT NULL AND proposal_json IS NOT NULL"
				+ " AND image_description_json IS NOT NULL AND agent_output_json IS NOT NULL AND failed_stage IS NULL"
				+ " FROM cases WHERE id = :id").param("id", caseId).query(Boolean.class).single()).isTrue();
		String first = jdbc.sql("SELECT content FROM case_messages WHERE case_id = :id AND role = 'ASSISTANT'"
				+ " AND kind = 'FIRST' AND status = 'COMPLETE'").param("id", caseId).query(String.class).single();
		assertThat(first).startsWith("Dzień dobry,").contains("### Proponowana decyzja");

		JsonNode view = json.readTree(sendPlain(java.net.http.HttpRequest.newBuilder(
				java.net.URI.create(baseUrl() + "/api/cases/" + caseId)).GET().build()).body());
		assertThat(view.get("orderVerification").asString()).isEqualTo("VERIFIED");
		assertThat(view.get("messages")).hasSize(1);
	}
}
