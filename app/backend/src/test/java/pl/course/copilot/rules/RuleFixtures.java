package pl.course.copilot.rules;

import java.time.LocalDate;
import java.util.List;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.OrderVerification;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.common.RuleResult;
import pl.course.copilot.llm.TestAppProperties;

/** Shared builders for the rule tests; the catalogue is the real one over the configured card folder. */
final class RuleFixtures {

	static final LocalDate BUSINESS = LocalDate.parse("2026-07-01");
	private static KnownIssueCatalogue catalogue;

	private RuleFixtures() {
	}

	static synchronized KnownIssueCatalogue catalogue() {
		if (catalogue == null) {
			catalogue = new KnownIssueCatalogue(TestAppProperties.load());
		}
		return catalogue;
	}

	static RuleEngine engine() {
		return new RuleEngine(catalogue());
	}

	static RuleInput verified(CaseType type, ReasonCategory reason, String status, String purchase, long productId,
			String productName, LocalDate business) {
		return new RuleInput(type, reason, OrderVerification.VERIFIED, status, LocalDate.parse(purchase), "ORDER",
				productId, productName, "ORD-1", business);
	}

	static RuleInput returnCase(ReasonCategory reason, String purchase, LocalDate business) {
		return verified(CaseType.RETURN, reason, "completed", purchase, 1L, "Nexon X15", business);
	}

	static RuleInput complaint(ReasonCategory reason, String purchase, Long productId, String productName) {
		return new RuleInput(CaseType.COMPLAINT, reason, OrderVerification.VERIFIED, "completed",
				LocalDate.parse(purchase), "ORDER", productId, productName, "ORD-1", BUSINESS);
	}

	static RuleResult rule(List<RuleResult> all, RuleId id) {
		return all.stream().filter(r -> r.id() == id).findFirst().orElseThrow();
	}

	static RuleOutcome outcome(RuleInput in, RuleId id) {
		return rule(engine().evaluate(in), id).result();
	}
}
