package pl.course.copilot.cases.view;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.Decision;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.JudgmentId;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.Proposal;
import tools.jackson.databind.json.JsonMapper;

/**
 * The panel's conflict sides use the same Polish wording as the "Konflikt" section of the first message
 * (found 2026-12-04 on a real case: {@code aiSide} was the raw code "ACCEPTED").
 */
class ProposalConflictViewTest {

	private static final JsonMapper JSON = JsonMapper.builder().build();
	private static final List<Judgment> JUDGMENTS = List.of(
			new Judgment(JudgmentId.J3, "Proponowana decyzja", "ACCEPTED", 0.61, 0.8, true, true));

	private static Proposal proposal(boolean j3Conflict, boolean agentConflict) {
		return new Proposal(Decision.ACCEPTED, NextStep.NEEDS_REVIEW, "STEP5C", "Wymagana diagnoza serwisu.", false,
				List.of(), List.of(), j3Conflict, agentConflict, false);
	}

	@Test
	void agentDisagreementShowsTheAgentsTextAndTheCodeSide() {
		var agent = JSON.readTree("{\"ownReadingAgrees\":false,\"disagreementPl\":\"Sprawa wymaga diagnozy.\"}");

		CaseView.Conflict c = CaseViewAssembler.conflict(proposal(false, true), JUDGMENTS, agent);

		assertThat(c.present()).isTrue();
		assertThat(c.aiSide()).isEqualTo("Sprawa wymaga diagnozy.");
		assertThat(c.otherSide()).isEqualTo("Uznana — Wymagana diagnoza serwisu.");
	}

	@Test
	void j3ConflictShowsTheJudgmentLabelValueAndProbability() {
		CaseView.Conflict c = CaseViewAssembler.conflict(proposal(true, false), JUDGMENTS, null);

		assertThat(c.aiSide()).isEqualTo("Proponowana decyzja (J3): Uznana, pewność 61%");
		assertThat(c.aiSide()).doesNotContain("ACCEPTED");
	}

	@Test
	void noConflictHasNoSides() {
		CaseView.Conflict c = CaseViewAssembler.conflict(proposal(false, false), JUDGMENTS, null);

		assertThat(c).isEqualTo(new CaseView.Conflict(false, null, null));
	}
}
