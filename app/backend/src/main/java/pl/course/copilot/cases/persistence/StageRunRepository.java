package pl.course.copilot.cases.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import pl.course.copilot.common.Stage;
import pl.course.copilot.common.StageStatus;
import pl.course.copilot.persistence.AppRead;

/** Stage runs (ADR-004 section 4); the attempt counter is per case and stage. */
@Repository
public class StageRunRepository {

	private final JdbcClient writer;
	private final JdbcClient reader;
	private final WriterTransactions tx;
	private final Clock clock;

	public StageRunRepository(JdbcClient writer, @AppRead JdbcClient reader, WriterTransactions tx, Clock clock) {
		this.writer = writer;
		this.reader = reader;
		this.tx = tx;
		this.clock = clock;
	}

	/** Records a STARTED run and returns its attempt number (1 for the first run of the stage). */
	public int start(long caseId, Stage stage) {
		return tx.call(() -> {
			int attempt = writer.sql("SELECT COALESCE(MAX(attempt), 0) + 1 FROM stage_runs WHERE case_id = :c AND stage = :s")
					.param("c", caseId).param("s", stage.code()).query(Integer.class).single();
			writer.sql("""
					INSERT INTO stage_runs(case_id, stage, attempt, status, started_at)
					VALUES (:c, :s, :a, 'STARTED', :now)""")
					.param("c", caseId).param("s", stage.code()).param("a", attempt)
					.param("now", Timestamps.now(clock)).update();
			return attempt;
		});
	}

	public void finish(long caseId, Stage stage, int attempt, StageRunResult r) {
		int updated = writer.sql("""
				UPDATE stage_runs SET status = :status, finished_at = :now, model_id = :model, latency_ms = :latency,
				    http_status = :http, error_code = :code, error_message = :message, input_tokens = :in,
				    output_tokens = :out, cost_usd = :cost, raw_response_json = :raw
				WHERE case_id = :c AND stage = :s AND attempt = :a""")
				.param("status", r.status().code()).param("now", Timestamps.now(clock)).param("model", r.modelId())
				.param("latency", r.latencyMs()).param("http", r.httpStatus()).param("code", r.errorCode())
				.param("message", r.errorMessage()).param("in", r.inputTokens()).param("out", r.outputTokens())
				.param("cost", r.costUsd()).param("raw", r.rawResponseJson())
				.param("c", caseId).param("s", stage.code()).param("a", attempt).update();
		if (updated == 0) {
			throw new IllegalArgumentException("No run " + stage + "#" + attempt + " for case " + caseId);
		}
	}

	/** The latest attempt of every stage that has run, in pipeline order. */
	public List<StageRunRecord> latestAttempts(long caseId) {
		List<StageRunRecord> all = reader.sql("""
				SELECT id, case_id, stage, attempt, status, started_at, finished_at, model_id, latency_ms, http_status,
				       error_code, error_message, input_tokens, output_tokens, cost_usd, raw_response_json
				FROM stage_runs r
				WHERE case_id = :c AND attempt = (SELECT MAX(attempt) FROM stage_runs
				                                  WHERE case_id = r.case_id AND stage = r.stage)""")
				.param("c", caseId).query(StageRunRepository::map).list();
		return all.stream().sorted(java.util.Comparator.comparing(StageRunRecord::stage)).toList();
	}

	private static StageRunRecord map(ResultSet rs, int n) throws SQLException {
		return new StageRunRecord(rs.getLong("id"), rs.getLong("case_id"), Stage.valueOf(rs.getString("stage")),
				rs.getInt("attempt"), StageStatus.valueOf(rs.getString("status")), rs.getString("started_at"),
				rs.getString("finished_at"), rs.getString("model_id"), longOrNull(rs, "latency_ms"),
				intOrNull(rs, "http_status"), rs.getString("error_code"), rs.getString("error_message"),
				longOrNull(rs, "input_tokens"), longOrNull(rs, "output_tokens"), doubleOrNull(rs, "cost_usd"),
				rs.getString("raw_response_json"));
	}

	private static Long longOrNull(ResultSet rs, String c) throws SQLException {
		long v = rs.getLong(c);
		return rs.wasNull() ? null : v;
	}

	private static Integer intOrNull(ResultSet rs, String c) throws SQLException {
		int v = rs.getInt(c);
		return rs.wasNull() ? null : v;
	}

	private static Double doubleOrNull(ResultSet rs, String c) throws SQLException {
		double v = rs.getDouble(c);
		return rs.wasNull() ? null : v;
	}
}
