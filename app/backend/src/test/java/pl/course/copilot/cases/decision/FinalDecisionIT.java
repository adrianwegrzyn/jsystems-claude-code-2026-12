package pl.course.copilot.cases.decision;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;

import pl.course.copilot.cases.persistence.CaseItSupport;
import pl.course.copilot.common.CaseStatus;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.NextStep;
import tools.jackson.databind.JsonNode;

class FinalDecisionIT extends CaseItSupport {

	private static final String CONFIRM = "{\"action\":\"CONFIRM\"}";

	private static String manual(String decision, String justification) {
		String d = decision == null ? "null" : "\"" + decision + "\"";
		String j = justification == null ? "null" : "\"" + justification + "\"";
		return "{\"action\":\"MANUAL\",\"decision\":" + d + ",\"justification\":" + j + "}";
	}

	private Http decide(long id, String body) {
		return post("/api/cases/" + id + "/decision", body);
	}

	@Test
	void confirmOnNeedsReviewIsConflict() {
		long id = caseIn(CaseStatus.AWAITING_DECISION, NextStep.NEEDS_REVIEW, Decision.ACCEPTED);
		assertThat(decide(id, CONFIRM).status()).isEqualTo(409);
		assertThat(cases.find(id).orElseThrow().status()).isEqualTo(CaseStatus.AWAITING_DECISION);
	}

	@Test
	void confirmOnReadyStoresTheProposalAsAi() {
		long id = caseIn(CaseStatus.AWAITING_DECISION, NextStep.READY, Decision.PARTIAL_REFUND);
		at("2099-04-01T12:00:00.250Z");
		Http r = decide(id, CONFIRM);
		assertThat(r.status()).isEqualTo(200);
		JsonNode body = tree(r);
		assertThat(body.get("status").asString()).isEqualTo("CLOSED");
		JsonNode fd = body.get("finalDecision");
		assertThat(fd.get("decision").asString()).isEqualTo("PARTIAL_REFUND");
		assertThat(fd.get("source").asString()).isEqualTo("AI");
		assertThat(fd.get("differsFromProposal").asBoolean()).isFalse();
		assertThat(fd.get("decidedAt").asString()).isEqualTo("2099-04-01T12:00:00.250Z");
	}

	@Test
	void confirmInFailedStateIsConflict() {
		long id = caseIn(CaseStatus.FAILED, NextStep.NEEDS_REVIEW, Decision.REJECTED);
		assertThat(decide(id, CONFIRM).status()).isEqualTo(409);
	}

	@Test
	void manualValidation() {
		long id = caseIn(CaseStatus.AWAITING_DECISION, NextStep.NEEDS_REVIEW, Decision.ACCEPTED);
		for (String bad : new String[] { manual("ACCEPTED", null), manual("ACCEPTED", ""), manual("ACCEPTED", "   ") }) {
			Http r = decide(id, bad);
			assertThat(r.status()).isEqualTo(400);
			assertThat(tree(r).get("detail").asString()).isEqualTo("Podaj uzasadnienie decyzji");
		}
		assertThat(decide(id, manual(null, "Powod")).status()).isEqualTo(400);
		assertThat(decide(id, manual("ACCEPTED", "x".repeat(2001))).status()).isEqualTo(400);
		assertThat(decide(id, "{\"action\":null}").status()).isEqualTo(400);
		assertThat(decide(id, "{\"action\":\"NOPE\"}").status()).isEqualTo(400);
		assertThat(cases.find(id).orElseThrow().status()).isEqualTo(CaseStatus.AWAITING_DECISION);
		// exactly 2000 characters is accepted
		assertThat(decide(id, manual("ACCEPTED", "x".repeat(2000))).status()).isEqualTo(200);
	}

	@Test
	void manualEqualToProposalDoesNotDiffer() {
		long id = caseIn(CaseStatus.AWAITING_DECISION, NextStep.READY, Decision.REJECTED);
		JsonNode fd = tree(decide(id, manual("REJECTED", "Zgadzam sie"))).get("finalDecision");
		assertThat(fd.get("source").asString()).isEqualTo("HUMAN");
		assertThat(fd.get("differsFromProposal").asBoolean()).isFalse();
		assertThat(fd.get("justification").asString()).isEqualTo("Zgadzam sie");
	}

	@Test
	void manualDifferentFromProposalDiffers() {
		long id = caseIn(CaseStatus.AWAITING_DECISION, NextStep.READY, Decision.REJECTED);
		JsonNode fd = tree(decide(id, manual("ACCEPTED", "Wyjatek"))).get("finalDecision");
		assertThat(fd.get("differsFromProposal").asBoolean()).isTrue();
	}

	@Test
	void manualWithoutProposalHasNullDiffers() {
		long id = caseIn(CaseStatus.FAILED, NextStep.NEEDS_REVIEW, null);
		Http r = decide(id, manual("PARTIAL_REFUND", "Brak propozycji"));
		assertThat(r.status()).isEqualTo(200);
		JsonNode fd = tree(r).get("finalDecision");
		assertThat(fd.get("differsFromProposal").isNull()).isTrue();
		assertThat(fd.get("decision").asString()).isEqualTo("PARTIAL_REFUND");
	}

	@Test
	void closedCaseRejectsAnotherDecision() {
		long id = caseIn(CaseStatus.AWAITING_DECISION, NextStep.READY, Decision.ACCEPTED);
		assertThat(decide(id, CONFIRM).status()).isEqualTo(200);
		for (String body : new String[] { CONFIRM, manual("REJECTED", "Zmiana") }) {
			Http r = decide(id, body);
			assertThat(r.status()).isEqualTo(409);
			assertThat(tree(r).get("detail").asString()).isEqualTo("Decyzja została już zapisana");
		}
	}

	@Test
	void processingCaseRejectsDecisions() {
		long id = caseIn(CaseStatus.PROCESSING, NextStep.READY, Decision.ACCEPTED);
		assertThat(decide(id, CONFIRM).status()).isEqualTo(409);
		assertThat(decide(id, manual("ACCEPTED", "Za wczesnie")).status()).isEqualTo(409);
		assertThat(cases.find(id).orElseThrow().status()).isEqualTo(CaseStatus.PROCESSING);
	}

	@Test
	void unknownCaseIsNotFound() {
		Http r = decide(987654, CONFIRM);
		assertThat(r.status()).isEqualTo(404);
		assertThat(tree(r).get("detail").asString()).isEqualTo("Nie znaleziono sprawy");
	}

	@Test
	void concurrentDecisionsAllowExactlyOne() throws Exception {
		long id = caseIn(CaseStatus.AWAITING_DECISION, NextStep.READY, Decision.ACCEPTED);
		try (ExecutorService pool = Executors.newFixedThreadPool(6)) {
			List<Callable<Integer>> calls = java.util.stream.IntStream.range(0, 6)
					.<Callable<Integer>>mapToObj(i -> () -> decide(id, manual("REJECTED", "Watek " + i)).status()).toList();
			List<Integer> statuses = new java.util.ArrayList<>();
			for (Future<Integer> f : pool.invokeAll(calls)) {
				statuses.add(f.get());
			}
			assertThat(statuses.stream().filter(s -> s == 200).count()).isEqualTo(1);
			assertThat(statuses.stream().filter(s -> s == 409).count()).isEqualTo(5);
		}
	}
}
