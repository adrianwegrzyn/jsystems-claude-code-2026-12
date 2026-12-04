package pl.course.copilot.decision;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.ImageDescription.ImageQuality;
import pl.course.copilot.common.ImageDescription.SignsOfUse;
import pl.course.copilot.common.ImageDescription.Tristate;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.decision.PrecedenceFixtures.Rules;

/**
 * TAC-003-04: when steps 1-2 match, no judgment, flag or agent reading changes the proposal decision. The next
 * step is READY (steps 1, 2a) or NEEDS_REVIEW (2b) unless injection, model failure, seller fault (R7) or the
 * agent raises it to NEEDS_REVIEW.
 */
class HardRuleInvarianceTest {

	private final DecisionPrecedence precedence = new DecisionPrecedence();

	private static final String[] YES_NO = {"TAK", "NIE"};
	private static final String[] DECISIONS = {"ACCEPTED", "REJECTED", "PARTIAL_REFUND"};
	private static final String[] STEPS = {"READY", "NEEDS_REVIEW", "ASK_CUSTOMER"};
	private static final double[] PROBS = {0.5, 0.8, 0.99};

	/** {@code baseNext} is the next step with no flag, no seller fault and no agent involvement. */
	private record HardCase(String name, CaseType type, Rules rules, NextStep baseNext, boolean sellerFault) {
	}

	private static List<HardCase> hardCases() {
		RuleOutcome n = RuleOutcome.NIESPELNIONA;
		RuleOutcome s = RuleOutcome.SPELNIONA;
		return List.of(
				new HardCase("step1", CaseType.COMPLAINT, Rules.complaint().cancelled(), NextStep.READY, false),
				new HardCase("step1 return", CaseType.RETURN, Rules.ret().cancelled(), NextStep.READY, false),
				new HardCase("step1 + seller fault", CaseType.COMPLAINT, Rules.complaint().cancelled().r7(s),
						NextStep.READY, true),
				new HardCase("step2a window", CaseType.RETURN, Rules.ret().r4(n), NextStep.READY, false),
				new HardCase("step2a warranty", CaseType.COMPLAINT, Rules.complaint().r5(n), NextStep.READY, false),
				new HardCase("step2a wrong item past warranty", CaseType.RETURN,
						Rules.ret().r4(RuleOutcome.NIE_DOTYCZY).r5(n).r7(s), NextStep.READY, true),
				new HardCase("step2b window", CaseType.RETURN, Rules.ret().r1(n).r4(n), NextStep.NEEDS_REVIEW, false),
				new HardCase("step2b warranty", CaseType.COMPLAINT, Rules.complaint().r1(RuleOutcome.BRAK_DANYCH).r5(n),
						NextStep.NEEDS_REVIEW, false));
	}

	private static List<ImageDescription> images() {
		List<ImageDescription> list = new ArrayList<>();
		list.add(null);
		list.add(PrecedenceFixtures.complaintImage(ImageQuality.UNCLEAR));
		for (SignsOfUse sg : SignsOfUse.values()) {
			for (Tristate t : Tristate.values()) {
				list.add(PrecedenceFixtures.returnImage(sg, t, false));
				list.add(PrecedenceFixtures.returnImage(sg, t, true));
			}
		}
		return list;
	}

	@Test
	void hardRuleDecisionNeverChangesAndNextStepFollowsTheRule() {
		int combinations = 0;
		for (HardCase hc : hardCases()) {
			for (String j1 : YES_NO) for (String j2 : YES_NO) for (String j3 : DECISIONS) for (String j4 : STEPS)
			for (double p : PROBS) {
				List<Judgment> js = PrecedenceFixtures.judgments(j1, p, j2, p, j3, p, j4, p);
				for (ImageDescription img : images()) {
					for (boolean injection : new boolean[] {false, true}) for (boolean failed : new boolean[] {false, true}) {
						check(hc, js, img, injection, failed);
						combinations++;
					}
				}
			}
			check(hc, null, null, false, true);
			check(hc, null, null, false, false);
			combinations += 2;
		}
		assertThat(combinations).isGreaterThan(10_000);
	}

	private void check(HardCase hc, List<Judgment> js, ImageDescription img, boolean injection, boolean failed) {
		Proposal p = precedence.decide(PrecedenceFixtures.input(hc.type(), hc.rules(), js, img, injection, failed));
		String label = hc.name() + " flags=" + injection + "/" + failed;
		boolean raised = injection || failed || hc.sellerFault();
		NextStep expectedNext = raised ? NextStep.NEEDS_REVIEW : hc.baseNext();

		assertThat(p.decision()).as(label).isEqualTo(Decision.REJECTED);
		assertThat(p.decidedByHardRule()).as(label).isTrue();
		assertThat(p.j3Conflict()).as(label).isFalse();
		assertThat(p.nextStep()).as(label + " next step").isEqualTo(expectedNext);
		assertThat(p.injectionDetected()).as(label).isEqualTo(injection);

		for (boolean agrees : new boolean[] {true, false}) {
			for (boolean suspected : new boolean[] {false, true}) {
				Proposal after = precedence.applyAgentReading(p, agrees, suspected);
				String l = label + " agent=" + agrees + "/" + suspected;
				assertThat(after.decision()).as(l).isEqualTo(Decision.REJECTED);
				assertThat(after.decidedByHardRule()).as(l).isTrue();
				NextStep next = (!agrees || suspected) ? NextStep.NEEDS_REVIEW : expectedNext;
				assertThat(after.nextStep()).as(l + " next step").isEqualTo(next);
			}
		}
	}
}
