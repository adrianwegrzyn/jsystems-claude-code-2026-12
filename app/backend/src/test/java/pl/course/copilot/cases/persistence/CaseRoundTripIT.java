package pl.course.copilot.cases.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

import pl.course.copilot.cases.view.CaseView;
import pl.course.copilot.cases.view.CaseViewAssembler;
import pl.course.copilot.common.ApiException;
import pl.course.copilot.common.AppliedThresholds;
import pl.course.copilot.common.CaseStatus;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.DecisionSource;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.JudgmentId;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.common.RuleResult;
import pl.course.copilot.common.Stage;
import pl.course.copilot.common.StageStatus;
import tools.jackson.databind.JsonNode;

class CaseRoundTripIT extends CaseItSupport {

	@Autowired
	StageRunRepository stageRuns;

	@Autowired
	ChatMessageRepository messages;

	@Autowired
	CaseImageRepository images;

	@Autowired
	CaseViewAssembler assembler;

	@Test
	void everythingSavedIsRestoredByTheView() {
		at("2099-03-01T08:00:00.007Z");
		long order = orderWithItems(2);
		long id = cases.insert(verifiedCase(order), image());

		assertThat(cases.find(id).orElseThrow().status()).isEqualTo(CaseStatus.PROCESSING);
		assertThat(images.find(id).orElseThrow().jpeg()).isEqualTo(image().jpeg());

		// IMAGE
		assertThat(stageRuns.start(id, Stage.IMAGE)).isEqualTo(1);
		ImageDescription desc = new ImageDescription("laptop", ImageDescription.ImageQuality.OK, false,
				"Laptop bez uszkodzen", ImageDescription.SignsOfUse.NONE, ImageDescription.Tristate.YES,
				ImageDescription.Tristate.YES, true, null, null);
		cases.saveStageOutput(id, Stage.IMAGE, new StageOutput.ImageOutput(desc));
		stageRuns.finish(id, Stage.IMAGE, 1, new StageRunResult(StageStatus.COMPLETED, "m/image", 1200L, 200, null,
				null, 10L, 20L, 0.001, "{\"raw\":1}"));

		// RULES
		LinkedHashMap<String, String> inputs = new LinkedHashMap<>();
		inputs.put("dni od zakupu", "15");
		inputs.put("limit", "14");
		RuleResult rule = new RuleResult(RuleId.R4, "Okno zwrotu (14 dni)", RuleOutcome.NIESPELNIONA, inputs, "Po terminie");
		stageRuns.start(id, Stage.RULES);
		cases.saveStageOutput(id, Stage.RULES,
				new StageOutput.RulesOutput(List.of(rule), proposal(Decision.REJECTED, NextStep.READY)));
		stageRuns.finish(id, Stage.RULES, 1, new StageRunResult(StageStatus.COMPLETED, null, 3L, null, null, null,
				null, null, null, null));

		// JEV
		Judgment j3 = new Judgment(JudgmentId.J3, "Rekomendowana decyzja", "REJECTED", 0.91, 0.8, false, true);
		AppliedThresholds thresholds = new AppliedThresholds(0.8, 0.8, 0.8, 0.8, Instant.parse("2099-03-01T08:00:00.007Z"));
		stageRuns.start(id, Stage.JEV);
		cases.saveStageOutput(id, Stage.JEV, new StageOutput.JevOutput(List.of(j3), thresholds, null));
		stageRuns.finish(id, Stage.JEV, 1, new StageRunResult(StageStatus.COMPLETED, "typesafe/jev", 500L, 200, null,
				null, null, null, null, "{}"));

		// AGENT fails first, then succeeds on attempt 2
		stageRuns.start(id, Stage.AGENT);
		stageRuns.finish(id, Stage.AGENT, 1, new StageRunResult(StageStatus.FAILED, "m/agent", 25000L, null,
				"MODEL_TIMEOUT", "timed out", null, null, null, null));
		cases.setStatus(id, CaseStatus.FAILED, Stage.AGENT);
		assertThat(assembler.assemble(id).orElseThrow().failedStage()).isEqualTo(Stage.AGENT);
		assertThat(stageRuns.start(id, Stage.AGENT)).isEqualTo(2);
		cases.saveStageOutput(id, Stage.AGENT, new StageOutput.AgentOutput(Map.of("ownReadingAgrees", true),
				proposal(Decision.REJECTED, NextStep.READY)));
		stageRuns.finish(id, Stage.AGENT, 2, new StageRunResult(StageStatus.COMPLETED, "m/agent", 4000L, 200, null,
				null, 5L, 6L, 0.002, "{}"));
		cases.setStatus(id, CaseStatus.AWAITING_DECISION, null);

		// chat
		at("2099-03-01T08:00:05.000Z");
		ChatMessage first = messages.append(id, new NewChatMessage(MessageRole.ASSISTANT, MessageKind.FIRST,
				"Pierwsza wiadomosc", MessageStatus.COMPLETE, null, 900L));
		ChatMessage q = messages.append(id, new NewChatMessage(MessageRole.USER, MessageKind.REPLY, "Pytanie?",
				MessageStatus.COMPLETE, null, null));
		ChatMessage reply = messages.append(id, new NewChatMessage(MessageRole.ASSISTANT, MessageKind.REPLY, "",
				MessageStatus.STOPPED, List.of(Map.of("name", "history", "summary", "3 wpisy")), 400L));
		messages.finish(reply.id(), "Odpowiedz", MessageStatus.COMPLETE, 410L);
		messages.updateStatus(q.id(), MessageStatus.FAILED);
		assertThat(List.of(first.seq(), q.seq(), reply.seq())).containsExactly(1, 2, 3);

		// final decision
		at("2099-03-01T09:00:00.500Z");
		cases.saveFinalDecision(id, Decision.ACCEPTED, DecisionSource.HUMAN, "Powod reczny", true);

		CaseView view = assembler.assemble(id).orElseThrow();
		assertThat(view.id()).isEqualTo(id);
		assertThat(view.status()).isEqualTo(CaseStatus.CLOSED);
		assertThat(view.form().get("description").asString()).isEqualTo("Opis");
		assertThat(view.order()).isNotNull();
		assertThat(view.order().orderNumber()).isEqualTo(order);
		assertThat(view.order().items()).hasSize(2);
		assertThat(view.imageDescription().text()).isEqualTo("Laptop bez uszkodzen");
		assertThat(view.imageUrl()).isEqualTo("/api/cases/" + id + "/image");
		assertThat(view.rules()).hasSize(1);
		assertThat(view.rules().get(0).inputs()).containsEntry("dni od zakupu", "15");
		assertThat(view.judgments()).extracting(Judgment::probability).containsExactly(0.91);
		assertThat(view.appliedThresholds().j3()).isEqualTo(0.8);
		assertThat(view.proposal().decision()).isEqualTo(Decision.REJECTED);
		assertThat(view.proposal().nextStep()).isEqualTo(NextStep.READY);
		assertThat(view.stages()).extracting(s -> s.stage().code() + ":" + s.attempt() + ":" + s.status().code())
				.containsExactly("IMAGE:1:COMPLETED", "RULES:1:COMPLETED", "JEV:1:COMPLETED", "AGENT:2:COMPLETED");
		assertThat(view.failedStage()).isNull();
		assertThat(view.messages()).extracting(m -> m.content()).containsExactly("Pierwsza wiadomosc", "Pytanie?",
				"Odpowiedz");
		assertThat(view.messages().get(1).status()).isEqualTo(MessageStatus.FAILED);
		assertThat(view.messages().get(2).createdAt()).isEqualTo("2099-03-01T08:00:05.000Z");
		assertThat(view.finalDecision().decision()).isEqualTo(Decision.ACCEPTED);
		assertThat(view.finalDecision().source()).isEqualTo(DecisionSource.HUMAN);
		assertThat(view.finalDecision().justification()).isEqualTo("Powod reczny");
		assertThat(view.finalDecision().differsFromProposal()).isTrue();
		assertThat(view.finalDecision().decidedAt()).isEqualTo("2099-03-01T09:00:00.500Z");
		assertThat(view.createdAt()).isEqualTo("2099-03-01T08:00:00.007Z");
		assertThat(view.updatedAt()).isEqualTo("2099-03-01T09:00:00.500Z");

		// stage run details persisted
		StageRunRecord failedRun = writeJdbc.sql("SELECT * FROM stage_runs WHERE case_id = :c AND stage = 'AGENT' AND attempt = 1")
				.param("c", id).query((rs, n) -> new StageRunRecord(rs.getLong("id"), id, Stage.AGENT, 1,
						StageStatus.valueOf(rs.getString("status")), rs.getString("started_at"), rs.getString("finished_at"),
						rs.getString("model_id"), rs.getLong("latency_ms"), null, rs.getString("error_code"),
						rs.getString("error_message"), null, null, null, null))
				.single();
		assertThat(failedRun.errorCode()).isEqualTo("MODEL_TIMEOUT");
		assertThat(failedRun.finishedAt()).isEqualTo("2099-03-01T08:00:00.007Z");

		// same data over HTTP
		Http r = get("/api/cases/" + id);
		assertThat(r.status()).isEqualTo(200);
		JsonNode body = tree(r);
		System.out.println("T14 CaseView: " + r.text());
		assertThat(body.get("status").asString()).isEqualTo("CLOSED");
		assertThat(body.get("type").asString()).isEqualTo("RETURN");
		assertThat(body.get("finalDecision").get("source").asString()).isEqualTo("HUMAN");
		assertThat(body.get("messages")).hasSize(3);

		Http img = get("/api/cases/" + id + "/image");
		assertThat(img.status()).isEqualTo(200);
		assertThat(img.headers().firstValue("Content-Type")).hasValue("image/jpeg");
		assertThat(img.headers().firstValue("Cache-Control")).hasValue("private, max-age=3600");
		assertThat(img.body()).isEqualTo(image().jpeg());

		// second decision is a conflict (guard in the WHERE clause)
		assertThatThrownBy(() -> cases.saveFinalDecision(id, Decision.REJECTED, DecisionSource.AI, null, false))
				.isInstanceOfSatisfying(ApiException.class, e -> {
					assertThat(e.status()).isEqualTo(HttpStatus.CONFLICT);
					assertThat(e.detailPl()).isEqualTo("Decyzja została już zapisana");
				});
		assertThat(cases.find(id).orElseThrow().finalDecision().decision()).isEqualTo(Decision.ACCEPTED);
	}

	@Test
	void unknownCaseAndMissingImageAreNotFound() {
		Http r = get("/api/cases/987654");
		assertThat(r.status()).isEqualTo(404);
		assertThat(tree(r).get("detail").asString()).isEqualTo("Nie znaleziono sprawy");
		assertThat(get("/api/cases/987654/image").status()).isEqualTo(404);

		long noImage = cases.insert(verifiedCase(orderWithItems(1)), null);
		assertThat(get("/api/cases/" + noImage).status()).isEqualTo(200);
		assertThat(tree(get("/api/cases/" + noImage)).get("imageUrl").isNull()).isTrue();
		assertThat(get("/api/cases/" + noImage + "/image").status()).isEqualTo(404);
		assertThat(get("/api/cases/abc").status()).isEqualTo(400);
	}

	@Test
	void concurrentAppendsGetUniqueIncreasingSequence() throws Exception {
		long id = cases.insert(verifiedCase(orderWithItems(1)), image());
		try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
			List<Future<ChatMessage>> futures = IntStream.range(0, 24).mapToObj(i -> pool.submit(
					() -> messages.append(id, new NewChatMessage(MessageRole.USER, MessageKind.REPLY, "m" + i,
							MessageStatus.COMPLETE, null, null)))).toList();
			for (Future<ChatMessage> f : futures) {
				f.get();
			}
		}
		assertThat(messages.list(id)).extracting(ChatMessage::seq).containsExactlyElementsOf(
				IntStream.rangeClosed(1, 24).boxed().toList());
	}
}
