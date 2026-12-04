package pl.course.copilot.decision;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.ImageDescription.SignsOfUse;
import pl.course.copilot.common.ImageDescription.Tristate;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.OrderVerification;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.llm.TestAppProperties;
import pl.course.copilot.rules.KnownIssueCatalogue;
import pl.course.copilot.rules.RuleEngine;
import pl.course.copilot.rules.RuleInput;

/** Feeds the real RuleEngine output into precedence: guards the wording contract between rules and decision. */
class RuleEngineIntegrationTest {

	private static final LocalDate BUSINESS = LocalDate.parse("2026-07-01");
	private static RuleEngine engine;
	private final DecisionPrecedence precedence = new DecisionPrecedence();

	@BeforeAll
	static void createEngine() {
		engine = new RuleEngine(new KnownIssueCatalogue(TestAppProperties.load()));
	}

	private static RuleInput verified(CaseType type, ReasonCategory reason, String status, String purchase) {
		return new RuleInput(type, reason, OrderVerification.VERIFIED, status, LocalDate.parse(purchase), "ORDER", 1L,
				"Nexon X15", "ORD-1", BUSINESS);
	}

	private Proposal decide(RuleInput rin, List<Judgment> js, ImageDescription img) {
		return precedence.decide(new PrecedenceInput(rin.caseType(), rin.reasonCategory(), engine.evaluate(rin), js, img,
				false, false));
	}

	private static final List<Judgment> J_5B = PrecedenceFixtures.judgments("NIE", "TAK", "REJECTED", "READY");

	@Test
	void cancelledOrderIsStep1() {
		Proposal p = decide(verified(CaseType.COMPLAINT, ReasonCategory.BATTERY_ISSUE, "cancelled", "2026-06-25"),
				PrecedenceFixtures.judgments("TAK", "NIE", "ACCEPTED", "READY"), null);

		assertThat(p.decision()).isEqualTo(Decision.REJECTED);
		assertThat(p.nextStep()).isEqualTo(NextStep.READY);
		assertThat(p.reasonCode()).isEqualTo(ReasonCode.STEP1_CANCELLED.name());
		assertThat(p.decidedByHardRule()).isTrue();
	}

	@Test
	void pendingOrderIsStep3NotStep1() {
		Proposal p = decide(verified(CaseType.COMPLAINT, ReasonCategory.BATTERY_ISSUE, "pending", "2026-06-25"), J_5B, null);

		assertThat(p.decision()).isEqualTo(Decision.REJECTED);
		assertThat(p.nextStep()).isEqualTo(NextStep.NEEDS_REVIEW);
		assertThat(p.reasonCode()).isEqualTo(ReasonCode.STEP3_PENDING.name());
		assertThat(p.decidedByHardRule()).isFalse();
	}

	@Test
	void completedUnusedReturnIsStep6a() {
		ImageDescription img = PrecedenceFixtures.returnImage(SignsOfUse.NONE, Tristate.YES, false);
		Proposal p = decide(verified(CaseType.RETURN, ReasonCategory.CHANGED_MIND, "completed", "2026-06-25"),
				PrecedenceFixtures.judgments("NIE", "NIE", "ACCEPTED", "READY"), img);

		assertThat(p.decision()).isEqualTo(Decision.ACCEPTED);
		assertThat(p.nextStep()).isEqualTo(NextStep.READY);
		assertThat(p.reasonCode()).isEqualTo(ReasonCode.STEP6A_RETURN_UNUSED.name());
	}

	@Test
	void wrongItemPastWarrantyIsRejectedButGoesToReview() {
		Proposal p = decide(verified(CaseType.RETURN, ReasonCategory.WRONG_ITEM_DELIVERED, "completed", "2024-06-01"),
				PrecedenceFixtures.judgments("NIE", "NIE", "ACCEPTED", "READY"), null);

		assertThat(p.decision()).isEqualTo(Decision.REJECTED);
		assertThat(p.nextStep()).isEqualTo(NextStep.NEEDS_REVIEW);
		assertThat(p.reasonCode()).isEqualTo(ReasonCode.STEP2A_WARRANTY.name());
		assertThat(p.decidedByHardRule()).isTrue();
	}

	@Test
	void returnOnDay15IsRejectedByTheWindow() {
		Proposal p = decide(verified(CaseType.RETURN, ReasonCategory.CHANGED_MIND, "completed", "2026-06-16"),
				PrecedenceFixtures.judgments("NIE", "NIE", "ACCEPTED", "READY"), null);

		assertThat(p.decision()).isEqualTo(Decision.REJECTED);
		assertThat(p.nextStep()).isEqualTo(NextStep.READY);
		assertThat(p.reasonCode()).isEqualTo(ReasonCode.STEP2A_RETURN_WINDOW.name());
	}

	@Test
	void returnOnDay14IsStillInsideTheWindow() {
		ImageDescription img = PrecedenceFixtures.returnImage(SignsOfUse.NONE, Tristate.YES, false);
		Proposal p = decide(verified(CaseType.RETURN, ReasonCategory.CHANGED_MIND, "completed", "2026-06-17"),
				PrecedenceFixtures.judgments("NIE", "NIE", "ACCEPTED", "READY"), img);

		assertThat(p.reasonCode()).isEqualTo(ReasonCode.STEP6A_RETURN_UNUSED.name());
	}

	@Test
	void unknownOrderIsStep2b() {
		RuleInput rin = new RuleInput(CaseType.RETURN, ReasonCategory.CHANGED_MIND, OrderVerification.NOT_FOUND, null,
				LocalDate.parse("2026-06-16"), "FORM", null, null, "ORD-404", BUSINESS);

		Proposal p = decide(rin, PrecedenceFixtures.judgments("NIE", "NIE", "ACCEPTED", "READY"), null);

		assertThat(p.decision()).isEqualTo(Decision.REJECTED);
		assertThat(p.nextStep()).isEqualTo(NextStep.NEEDS_REVIEW);
		assertThat(p.reasonCode()).isEqualTo(ReasonCode.STEP2B_RETURN_WINDOW.name());
	}
}
