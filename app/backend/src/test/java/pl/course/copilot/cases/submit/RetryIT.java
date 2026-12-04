package pl.course.copilot.cases.submit;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpRequest;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.Test;

import pl.course.copilot.cases.pipeline.StageEventSink;
import pl.course.copilot.common.Stage;
import pl.course.copilot.llm.jev.JevJudge;
import tools.jackson.databind.JsonNode;

/**
 * TAC-001-06. The failed case is produced by a real failure: a pipeline whose JEV stage has a 1 ms timeout runs the
 * real IMAGE and RULES stages and the real (timed out) Jev call. The retry then goes over HTTP into the application
 * with its normal timeouts and real endpoints.
 */
class RetryIT extends SubmitItSupport {

	private long failedJevCase() {
		OrderRow order = singleItemOrder("completed", null);
		long caseId = createCase(complaintOn(order, "Telefon bardzo szybko traci ładunek baterii i wyłącza się."),
				"phone-1.jpg");
		JevJudge impatient = new JevJudge(jevClient, propsWith(Duration.ofMillis(1), null));
		pipeline(imageAnalyzer, impatient).run(caseId, Stage.IMAGE, StageEventSink.detached());
		assertThat(caseStatus(caseId)).isEqualTo("FAILED");
		return caseId;
	}

	@Test
	void retryRerunsOnlyTheFailedStageAndTheLaterOnes() {
		long caseId = failedJevCase();
		List<RunRow> before = runs(caseId);
		System.out.println("RETRY-IT stage_runs BEFORE: " + before);
		assertThat(before).extracting(RunRow::stage).containsExactly("IMAGE", "RULES", "JEV");
		String imageBefore = jdbc.sql("SELECT image_description_json FROM cases WHERE id = :id").param("id", caseId)
				.query(String.class).single();
		assertThat(jdbc.sql("SELECT failed_stage FROM cases WHERE id = :id").param("id", caseId)
				.query(String.class).single()).isEqualTo("JEV");

		Stream s = readAll(retryRequest(caseId));
		print("RetryIT", s);

		assertThat(s.status()).isEqualTo(200);
		assertThat(s.names()).containsExactly("stage", "stage", "stage", "stage", "done");
		assertThat(s.events().get(0).tree(json).get("stage").asString()).isEqualTo("JEV");
		JsonNode done = s.events().get(4).tree(json);
		assertThat(done.get("status").asString()).isEqualTo("AWAITING_DECISION");

		List<RunRow> after = runs(caseId);
		System.out.println("RETRY-IT stage_runs AFTER: " + after);
		assertThat(after).extracting(r -> r.stage() + "#" + r.attempt() + ":" + r.status()).containsExactly(
				"IMAGE#1:COMPLETED", "RULES#1:COMPLETED", "JEV#1:FAILED", "JEV#2:COMPLETED", "AGENT#1:COMPLETED");
		assertThat(caseStatus(caseId)).isEqualTo("AWAITING_DECISION");
		assertThat(jdbc.sql("SELECT image_description_json FROM cases WHERE id = :id").param("id", caseId)
				.query(String.class).single()).isEqualTo(imageBefore);
		assertThat(jdbc.sql("SELECT failed_stage IS NULL AND judgments_json IS NOT NULL FROM cases WHERE id = :id")
				.param("id", caseId).query(Boolean.class).single()).isTrue();
		assertThat(jdbc.sql("SELECT count(*) FROM case_messages WHERE case_id = :id AND kind = 'FIRST'")
				.param("id", caseId).query(Long.class).single()).isEqualTo(1L);
	}

	@Test
	void retryIsRefusedUnlessTheCaseFailed() {
		OrderRow order = singleItemOrder("completed", null);
		long awaiting = createCase(complaintOn(order, "Telefon bardzo szybko traci ładunek baterii."), "phone-1.jpg");
		cases.setStatus(awaiting, pl.course.copilot.common.CaseStatus.AWAITING_DECISION, null);
		Plain r = sendPlain(retryRequest(awaiting));
		assertThat(r.status()).isEqualTo(409);
		assertThat(json.readTree(r.body()).get("detail").asString()).isEqualTo("Sprawa nie wymaga ponowienia");

		long processing = createCase(complaintOn(order, "Telefon bardzo szybko traci ładunek baterii."), "phone-1.jpg");
		Plain p = sendPlain(retryRequest(processing));
		assertThat(p.status()).isEqualTo(409);
		assertThat(json.readTree(p.body()).get("detail").asString()).isEqualTo("Sprawa jest w trakcie przetwarzania");

		assertThat(sendPlain(retryRequest(999_999_999L)).status()).isEqualTo(404);
	}

	@Test
	void aDoubleClickStartsOnlyOnePipeline() throws Exception {
		long caseId = failedJevCase();
		HttpRequest request = retryRequest(caseId);
		CountDownLatch go = new CountDownLatch(1);
		CompletableFuture<Integer> a = CompletableFuture.supplyAsync(() -> statusAfter(go, request));
		CompletableFuture<Integer> b = CompletableFuture.supplyAsync(() -> statusAfter(go, request));
		go.countDown();
		List<Integer> statuses = List.of(a.get(), b.get());
		System.out.println("RETRY-IT concurrent statuses: " + statuses);

		assertThat(statuses).containsExactlyInAnyOrder(200, 409);
		assertThat(runs(caseId)).filteredOn(r -> "JEV".equals(r.stage())).hasSize(2);
		assertThat(caseStatus(caseId)).isEqualTo("AWAITING_DECISION");
	}

	/** Sends once the latch opens; a 200 stream is read to its end so that the pipeline has finished. */
	private int statusAfter(CountDownLatch go, HttpRequest request) {
		try {
			go.await();
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		return readAll(request).status();
	}
}
