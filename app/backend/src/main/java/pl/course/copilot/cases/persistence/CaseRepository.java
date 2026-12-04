package pl.course.copilot.cases.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import pl.course.copilot.common.ApiException;
import pl.course.copilot.common.AppliedThresholds;
import pl.course.copilot.common.CaseStatus;
import pl.course.copilot.common.CaseType;
import pl.course.copilot.common.Decision;
import pl.course.copilot.common.DecisionSource;
import pl.course.copilot.common.ErrorCode;
import pl.course.copilot.common.ImageDescription;
import pl.course.copilot.common.Judgment;
import pl.course.copilot.common.NextStep;
import pl.course.copilot.common.OrderVerification;
import pl.course.copilot.common.Proposal;
import pl.course.copilot.common.ReasonCategory;
import pl.course.copilot.common.RuleResult;
import pl.course.copilot.common.Stage;
import pl.course.copilot.persistence.AppRead;
import tools.jackson.core.type.TypeReference;

/** Case persistence (ADR-004 section 5). Writes use the writer; reads use the read-only pool. */
@Repository
public class CaseRepository {

	static final String CLOSED_TEXT = "Decyzja została już zapisana";
	static final String PROCESSING_TEXT = "Sprawa jest w trakcie przetwarzania";
	static final String NOT_FOUND_TEXT = "Nie znaleziono sprawy";

	private static final String SELECT = """
			SELECT id, status, case_type, reason_category, form_json, order_verification, order_number_entered,
			       order_id, order_item_id, customer_id, product_id, differences_json, purchase_date_effective,
			       business_date, image_description_json, rules_json, judgments_json, applied_thresholds_json,
			       proposal_json, proposed_decision, next_step, agent_output_json, injection_detected, failed_stage,
			       final_decision, decision_source, justification, differs_from_proposal, decided_at,
			       created_at, updated_at
			FROM cases WHERE id = :id""";

	private final JdbcClient writer;
	private final JdbcClient reader;
	private final WriterTransactions tx;
	private final Clock clock;
	private final JsonColumns json;

	public CaseRepository(JdbcClient writer, @AppRead JdbcClient reader, WriterTransactions tx, Clock clock,
			JsonColumns json) {
		this.writer = writer;
		this.reader = reader;
		this.tx = tx;
		this.clock = clock;
		this.json = json;
	}

	/** Inserts the case (status PROCESSING) and, when not null, its reduced image in one transaction. */
	public long insert(NewCase c, NewCaseImage image) {
		return tx.call(() -> {
			String now = Timestamps.now(clock);
			GeneratedKeyHolder keys = new GeneratedKeyHolder();
			writer.sql("""
					INSERT INTO cases(status, case_type, reason_category, form_json, order_verification,
					    order_number_entered, order_id, order_item_id, customer_id, product_id, differences_json,
					    purchase_date_effective, business_date, created_at, updated_at)
					VALUES ('PROCESSING', :type, :reason, :form, :verification, :numberEntered, :orderId, :itemId,
					    :customerId, :productId, :differences, :purchaseDate, :businessDate, :now, :now)""")
					.param("type", c.caseType().code())
					.param("reason", c.reasonCategory().code())
					.param("form", json.write(c.form()))
					.param("verification", c.orderVerification().code())
					.param("numberEntered", c.orderNumberEntered())
					.param("orderId", c.orderId())
					.param("itemId", c.orderItemId())
					.param("customerId", c.customerId())
					.param("productId", c.productId())
					.param("differences", json.write(c.differences() == null ? List.of() : c.differences()))
					.param("purchaseDate", c.purchaseDateEffective())
					.param("businessDate", c.businessDate())
					.param("now", now)
					.update(keys);
			long id = keys.getKey().longValue();
			if (image != null) {
				writer.sql("""
						INSERT INTO case_images(case_id, jpeg, width, height, original_format, original_bytes, created_at)
						VALUES (:id, :jpeg, :w, :h, :format, :bytes, :now)""")
						.param("id", id).param("jpeg", image.jpeg()).param("w", image.width())
						.param("h", image.height()).param("format", image.originalFormat().code())
						.param("bytes", image.originalBytes()).param("now", now).update();
			}
			return id;
		});
	}

	/** Saves the output of a stage; a non-null proposal also updates the proposal columns. */
	public void saveStageOutput(long caseId, Stage stage, StageOutput output) {
		tx.run(() -> {
			String now = Timestamps.now(clock);
			Proposal proposal;
			switch (output) {
				case StageOutput.ImageOutput o -> {
					requireUpdated(caseId, writer.sql("UPDATE cases SET image_description_json = :v, updated_at = :now WHERE id = :id")
							.param("v", json.write(o.description())).param("now", now).param("id", caseId).update());
					proposal = null;
				}
				case StageOutput.RulesOutput o -> {
					requireUpdated(caseId, writer.sql("UPDATE cases SET rules_json = :v, updated_at = :now WHERE id = :id")
							.param("v", json.write(o.rules())).param("now", now).param("id", caseId).update());
					proposal = o.proposal();
				}
				case StageOutput.JevOutput o -> {
					requireUpdated(caseId, writer.sql("""
							UPDATE cases SET judgments_json = :j, applied_thresholds_json = :t, updated_at = :now
							WHERE id = :id""")
							.param("j", json.write(o.judgments())).param("t", json.write(o.thresholds()))
							.param("now", now).param("id", caseId).update());
					proposal = o.proposal();
				}
				case StageOutput.AgentOutput o -> {
					requireUpdated(caseId, writer.sql("UPDATE cases SET agent_output_json = :v, updated_at = :now WHERE id = :id")
							.param("v", json.write(o.agentOutput())).param("now", now).param("id", caseId).update());
					proposal = o.proposal();
				}
			}
			if (proposal != null) {
				saveProposal(caseId, proposal);
			}
		});
	}

	/** Stores the proposal, the proposed decision, the next step and the injection flag. */
	public void saveProposal(long caseId, Proposal proposal) {
		requireUpdated(caseId, writer.sql("""
				UPDATE cases SET proposal_json = :p, proposed_decision = :d, next_step = :n, injection_detected = :i,
				    updated_at = :now
				WHERE id = :id""")
				.param("p", json.write(proposal))
				.param("d", proposal.decision() == null ? null : proposal.decision().code())
				.param("n", proposal.nextStep() == null ? null : proposal.nextStep().code())
				.param("i", proposal.injectionDetected() ? 1 : 0)
				.param("now", Timestamps.now(clock)).param("id", caseId).update());
	}

	public void setNextStep(long caseId, NextStep nextStep) {
		requireUpdated(caseId, writer.sql("UPDATE cases SET next_step = :n, updated_at = :now WHERE id = :id")
				.param("n", nextStep == null ? null : nextStep.code()).param("now", Timestamps.now(clock))
				.param("id", caseId).update());
	}

	/** Sets the status and the failed stage (null clears it). */
	public void setStatus(long caseId, CaseStatus status, Stage failedStage) {
		requireUpdated(caseId, writer.sql("""
				UPDATE cases SET status = :s, failed_stage = :f, updated_at = :now WHERE id = :id""")
				.param("s", status.code()).param("f", failedStage == null ? null : failedStage.code())
				.param("now", Timestamps.now(clock)).param("id", caseId).update());
	}

	/**
	 * Saves the final decision and closes the case. The guard {@code status IN (AWAITING_DECISION, FAILED)}
	 * is part of the WHERE clause; no updated row means 409 (or 404 when the case does not exist).
	 */
	public void saveFinalDecision(long caseId, Decision decision, DecisionSource source, String justification,
			Boolean differsFromProposal) {
		String now = Timestamps.now(clock);
		int updated = writer.sql("""
				UPDATE cases SET final_decision = :d, decision_source = :src, justification = :j,
				    differs_from_proposal = :diff, decided_at = :now, status = 'CLOSED', updated_at = :now
				WHERE id = :id AND status IN ('AWAITING_DECISION', 'FAILED')""")
				.param("d", decision.code()).param("src", source.code()).param("j", justification)
				.param("diff", differsFromProposal == null ? null : (differsFromProposal ? 1 : 0))
				.param("now", now).param("id", caseId).update();
		if (updated == 0) {
			String status = writer.sql("SELECT status FROM cases WHERE id = :id").param("id", caseId)
					.query(String.class).optional().orElseThrow(
							() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, NOT_FOUND_TEXT));
			throw new ApiException(HttpStatus.CONFLICT, ErrorCode.CONFLICT,
					CaseStatus.CLOSED.code().equals(status) ? CLOSED_TEXT : PROCESSING_TEXT);
		}
	}

	/** Ids of the cases in a status, oldest first (used by the startup sweep of interrupted runs). */
	public List<Long> findIdsByStatus(CaseStatus status) {
		return reader.sql("SELECT id FROM cases WHERE status = :s ORDER BY id").param("s", status.code())
				.query(Long.class).list();
	}

	public Optional<CaseRecord> find(long caseId) {
		return reader.sql(SELECT).param("id", caseId).query(this::map).optional();
	}

	private CaseRecord map(ResultSet rs, int n) throws SQLException {
		String finalDecision = rs.getString("final_decision");
		CaseRecord.FinalDecisionRecord fd = finalDecision == null ? null
				: new CaseRecord.FinalDecisionRecord(Decision.valueOf(finalDecision),
						DecisionSource.valueOf(rs.getString("decision_source")), rs.getString("justification"),
						nullableBool(rs, "differs_from_proposal"), rs.getString("decided_at"));
		String proposed = rs.getString("proposed_decision");
		String next = rs.getString("next_step");
		String failed = rs.getString("failed_stage");
		return new CaseRecord(
				rs.getLong("id"),
				CaseStatus.valueOf(rs.getString("status")),
				CaseType.valueOf(rs.getString("case_type")),
				ReasonCategory.valueOf(rs.getString("reason_category")),
				json.tree(rs.getString("form_json")),
				OrderVerification.valueOf(rs.getString("order_verification")),
				rs.getString("order_number_entered"),
				nullableLong(rs, "order_id"), nullableLong(rs, "order_item_id"),
				nullableLong(rs, "customer_id"), nullableLong(rs, "product_id"),
				json.read(rs.getString("differences_json"), new TypeReference<List<Difference>>() {
				}),
				rs.getString("purchase_date_effective"), rs.getString("business_date"),
				json.read(rs.getString("image_description_json"), ImageDescription.class),
				json.read(rs.getString("rules_json"), new TypeReference<List<RuleResult>>() {
				}),
				json.read(rs.getString("judgments_json"), new TypeReference<List<Judgment>>() {
				}),
				json.read(rs.getString("applied_thresholds_json"), AppliedThresholds.class),
				json.read(rs.getString("proposal_json"), Proposal.class),
				proposed == null ? null : Decision.valueOf(proposed),
				next == null ? null : NextStep.valueOf(next),
				json.tree(rs.getString("agent_output_json")),
				rs.getInt("injection_detected") == 1,
				failed == null ? null : Stage.valueOf(failed),
				fd, rs.getString("created_at"), rs.getString("updated_at"));
	}

	static Long nullableLong(ResultSet rs, String column) throws SQLException {
		long v = rs.getLong(column);
		return rs.wasNull() ? null : v;
	}

	private static Boolean nullableBool(ResultSet rs, String column) throws SQLException {
		int v = rs.getInt(column);
		return rs.wasNull() ? null : v == 1;
	}

	private static void requireUpdated(long caseId, int updated) {
		if (updated == 0) {
			throw new IllegalArgumentException("Case " + caseId + " does not exist");
		}
	}
}
