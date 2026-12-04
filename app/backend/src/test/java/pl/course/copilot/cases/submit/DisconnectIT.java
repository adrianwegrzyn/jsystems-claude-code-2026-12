package pl.course.copilot.cases.submit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

/** TAC-001-02: closing the stream right after {@code case} does not stop the pipeline. */
class DisconnectIT extends SubmitItSupport {

	@Test
	void caseFinishesAfterTheClientDisconnects() {
		OrderRow order = singleItemOrder("completed", null);
		SseEvent first = readUntilThenClose(submitRequest(List.of(
				casePart(complaintOn(order, "Telefon bardzo szybko traci ładunek baterii i wyłącza się.")),
				imagePart("phone-1.jpg", "image/jpeg", example("phone-1.jpg")))), "case");
		long caseId = first.tree(json).get("caseId").asLong();

		String status = awaitNotProcessing(caseId, Duration.ofMinutes(3));
		System.out.println("DISCONNECT-IT case " + caseId + " -> " + status + " runs=" + runs(caseId));

		assertThat(status).isIn("AWAITING_DECISION", "FAILED");
		assertThat(runs(caseId)).extracting(RunRow::stage).contains("IMAGE", "RULES");
		assertThat(jdbc.sql("SELECT rules_json IS NOT NULL FROM cases WHERE id = :id").param("id", caseId)
				.query(Boolean.class).single()).isTrue();
		assertThat(runs(caseId)).noneMatch(r -> "STARTED".equals(r.status()));
	}
}
