package pl.course.copilot.rules;

import static org.assertj.core.api.Assertions.assertThat;
import static pl.course.copilot.rules.RuleFixtures.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.OrderVerification;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleId;
import pl.course.copilot.common.RuleOutcome;
import pl.course.copilot.common.RuleResult;

/** TAC-003-01 over a generated grid of inputs. */
class RuleResultContractTest {

	private static final Set<RuleOutcome> GENERAL = EnumSet.of(RuleOutcome.SPELNIONA, RuleOutcome.NIESPELNIONA,
			RuleOutcome.NIE_DOTYCZY, RuleOutcome.BRAK_DANYCH);

	private static final Map<RuleId, Set<RuleOutcome>> ALLOWED = Map.of(
			RuleId.R1, EnumSet.of(RuleOutcome.SPELNIONA, RuleOutcome.NIESPELNIONA, RuleOutcome.BRAK_DANYCH),
			RuleId.R2, EnumSet.of(RuleOutcome.SPELNIONA, RuleOutcome.NIESPELNIONA, RuleOutcome.BRAK_DANYCH),
			RuleId.R3, EnumSet.of(RuleOutcome.SPELNIONA, RuleOutcome.BRAK_DANYCH),
			RuleId.R4, GENERAL,
			RuleId.R5, GENERAL,
			RuleId.R6, EnumSet.of(RuleOutcome.KWALIFIKUJE_SIE, RuleOutcome.NIE_KWALIFIKUJE_SIE,
					RuleOutcome.BRAK_ZNANEGO_PROBLEMU, RuleOutcome.BRAK_KARTY_PRODUKTU, RuleOutcome.BRAK_DANYCH,
					RuleOutcome.NIE_DOTYCZY),
			RuleId.R7, EnumSet.of(RuleOutcome.SPELNIONA, RuleOutcome.NIE_DOTYCZY));

	private static List<RuleInput> grid() {
		List<RuleInput> inputs = new ArrayList<>();
		String[] statuses = { "completed", "cancelled", "pending", null };
		String[] dates = { null, "2024-01-31", "2024-02-29", "2025-09-30", "2025-10-01", "2026-06-16", "2026-06-17", "2026-07-01" };
		Long[] products = { null, 1L, 2L, 3L, 8L, 9L, 12L, 60L };
		String[] sources = { "ORDER", "FORM" };
		for (CaseType type : CaseType.values()) {
			List<ReasonCategory> reasons = new ArrayList<>(ReasonCategory.forType(type));
			reasons.add(null);
			for (ReasonCategory reason : reasons) {
				for (OrderVerification v : OrderVerification.values()) {
					for (String status : statuses) {
						for (String date : dates) {
							for (Long product : products) {
								for (String src : sources) {
									for (String bd : new String[] { "2026-07-01", "2026-08-01" }) {
										inputs.add(new RuleInput(type, reason, v, status,
												date == null ? null : LocalDate.parse(date), src, product,
												product == null ? null : "Produkt " + product,
												v == OrderVerification.NOT_PROVIDED ? null : "ORD-1", LocalDate.parse(bd)));
									}
								}
							}
						}
					}
				}
			}
		}
		return inputs;
	}

	@Test
	void everyRuleReturnsOneAllowedOutcomeWithInputsAndExplanation() {
		var engine = engine();
		List<RuleInput> inputs = grid();
		assertThat(inputs.size()).isGreaterThan(5000);
		for (RuleInput in : inputs) {
			List<RuleResult> results = engine.evaluate(in);
			assertThat(results).extracting(RuleResult::id).containsExactly(RuleId.values());
			for (RuleResult r : results) {
				assertThat(ALLOWED.get(r.id())).as("%s for %s", r.id(), in).contains(r.result());
				assertThat(r.inputs()).as("inputs of %s for %s", r.id(), in).isNotEmpty();
				assertThat(r.inputs().keySet()).allSatisfy(k -> assertThat(k).isNotBlank());
				assertThat(r.inputs().values()).allSatisfy(v -> assertThat(v).isNotNull());
				assertThat(r.explanationPl()).isNotBlank();
				assertThat(r.namePl()).isEqualTo(r.id().labelPl());
			}
		}
	}
}
