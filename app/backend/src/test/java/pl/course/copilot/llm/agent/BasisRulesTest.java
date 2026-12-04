package pl.course.copilot.llm.agent;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import pl.course.copilot.common.Decision;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.common.RuleResult;
import pl.course.copilot.decision.ReasonCode;

class BasisRulesTest {

	private static Set<RuleId> ids(List<RuleResult> rules) {
		return rules.stream().map(RuleResult::id).collect(Collectors.toSet());
	}

	private static Proposal p(ReasonCode code) {
		return AgentFixtures.proposal(Decision.REJECTED, NextStep.READY, code, false);
	}

	@ParameterizedTest
	@EnumSource(ReasonCode.class)
	void everyReasonCodeMapsToAtLeastOneRuleAndAlwaysIncludesR1(ReasonCode code) {
		for (List<RuleResult> rules : List.of(AgentFixtures.complaintRules(RuleOutcome.KWALIFIKUJE_SIE),
				AgentFixtures.returnDay15Rules())) {
			List<RuleResult> basis = BasisRules.forProposal(p(code), rules);
			assertThat(basis).isNotEmpty();
			assertThat(ids(basis)).contains(RuleId.R1);
		}
	}

	@Test
	void returnWindowCodesUseR4AndWarrantyCodesUseR5() {
		List<RuleResult> rules = AgentFixtures.returnDay15Rules();
		assertThat(BasisRules.forProposal(p(ReasonCode.STEP2A_RETURN_WINDOW), rules)).extracting(RuleResult::id)
				.containsExactly(RuleId.R1, RuleId.R4);
		assertThat(BasisRules.forProposal(p(ReasonCode.STEP2B_RETURN_WINDOW), rules)).extracting(RuleResult::id)
				.containsExactly(RuleId.R1, RuleId.R4);
		assertThat(BasisRules.forProposal(p(ReasonCode.STEP2A_WARRANTY), rules)).extracting(RuleResult::id)
				.containsExactly(RuleId.R1, RuleId.R5);
		assertThat(BasisRules.forProposal(p(ReasonCode.STEP2B_WARRANTY), rules)).extracting(RuleResult::id)
				.containsExactly(RuleId.R1, RuleId.R5);
	}

	@Test
	void resultIsInIdOrderAndSkipsMissingRules() {
		List<RuleResult> all = AgentFixtures.returnDay15Rules();
		List<RuleResult> shuffled = List.of(all.get(3), all.get(0));

		assertThat(BasisRules.forProposal(p(ReasonCode.STEP2A_RETURN_WINDOW), shuffled)).extracting(RuleResult::id)
				.containsExactly(RuleId.R1, RuleId.R4);
	}

	@Test
	void specificMappings() {
		List<RuleResult> c = AgentFixtures.complaintRules(RuleOutcome.KWALIFIKUJE_SIE);
		assertThat(BasisRules.forProposal(p(ReasonCode.STEP1_CANCELLED), c)).extracting(RuleResult::id)
				.containsExactly(RuleId.R1, RuleId.R2);
		assertThat(BasisRules.forProposal(p(ReasonCode.STEP3_SELLER_FAULT), c)).extracting(RuleResult::id)
				.containsExactly(RuleId.R1, RuleId.R7);
		assertThat(BasisRules.forProposal(p(ReasonCode.STEP5A_KNOWN_ISSUE), c)).extracting(RuleResult::id)
				.containsExactly(RuleId.R1, RuleId.R5, RuleId.R6);
		assertThat(BasisRules.forProposal(p(ReasonCode.STEP5C_SERVICE_DIAGNOSIS), c)).extracting(RuleResult::id)
				.containsExactly(RuleId.R1, RuleId.R5, RuleId.R6);
		assertThat(BasisRules.forProposal(p(ReasonCode.STEP3_NOT_QUALIFYING_MATCH), c)).extracting(RuleResult::id)
				.containsExactly(RuleId.R1, RuleId.R5, RuleId.R6);
		assertThat(BasisRules.forProposal(p(ReasonCode.STEP6A_RETURN_UNUSED), AgentFixtures.returnDay15Rules()))
				.extracting(RuleResult::id).containsExactly(RuleId.R1, RuleId.R4);
	}

	@Test
	void genericCodesUseRulesThatApplyToTheCase() {
		List<RuleResult> basis = BasisRules.forProposal(p(ReasonCode.STEP8_AGENT_CONFLICT),
				AgentFixtures.returnDay15Rules());

		assertThat(ids(basis)).contains(RuleId.R1, RuleId.R4).doesNotContain(RuleId.R5, RuleId.R6, RuleId.R7);
	}
}
