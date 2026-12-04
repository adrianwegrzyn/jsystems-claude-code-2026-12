package pl.course.copilot.cases.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import pl.course.copilot.persistence.AppRead;

/** Chat messages of a case; {@code seq} is assigned as max + 1 inside the writer transaction. */
@Repository
public class ChatMessageRepository {

	private final JdbcClient writer;
	private final JdbcClient reader;
	private final WriterTransactions tx;
	private final Clock clock;
	private final JsonColumns json;

	public ChatMessageRepository(JdbcClient writer, @AppRead JdbcClient reader, WriterTransactions tx, Clock clock,
			JsonColumns json) {
		this.writer = writer;
		this.reader = reader;
		this.tx = tx;
		this.clock = clock;
		this.json = json;
	}

	public ChatMessage append(long caseId, NewChatMessage m) {
		long id = tx.call(() -> {
			int seq = writer.sql("SELECT COALESCE(MAX(seq), 0) + 1 FROM case_messages WHERE case_id = :c")
					.param("c", caseId).query(Integer.class).single();
			GeneratedKeyHolder keys = new GeneratedKeyHolder();
			writer.sql("""
					INSERT INTO case_messages(case_id, seq, role, kind, content, status, tool_calls_json,
					    first_token_ms, created_at)
					VALUES (:c, :seq, :role, :kind, :content, :status, :tools, :ftm, :now)""")
					.param("c", caseId).param("seq", seq).param("role", m.role().name()).param("kind", m.kind().name())
					.param("content", m.content()).param("status", m.status().name())
					.param("tools", json.write(m.toolCalls())).param("ftm", m.firstTokenMs())
					.param("now", Timestamps.now(clock)).update(keys);
			return keys.getKey().longValue();
		});
		return writer.sql(SELECT + " WHERE id = :id").param("id", id).query(this::map).single();
	}

	public void updateStatus(long messageId, MessageStatus status) {
		writer.sql("UPDATE case_messages SET status = :s WHERE id = :id").param("s", status.name())
				.param("id", messageId).update();
	}

	/** Completes a streamed message: final text, status and the first-token latency. */
	public void finish(long messageId, String content, MessageStatus status, Long firstTokenMs) {
		writer.sql("UPDATE case_messages SET content = :c, status = :s, first_token_ms = :f WHERE id = :id")
				.param("c", content).param("s", status.name()).param("f", firstTokenMs).param("id", messageId).update();
	}

	public List<ChatMessage> list(long caseId) {
		return reader.sql(SELECT + " WHERE case_id = :c ORDER BY seq").param("c", caseId).query(this::map).list();
	}

	private static final String SELECT = """
			SELECT id, case_id, seq, role, kind, content, status, tool_calls_json, first_token_ms, created_at
			FROM case_messages""";

	private ChatMessage map(ResultSet rs, int n) throws SQLException {
		long ftm = rs.getLong("first_token_ms");
		Long firstToken = rs.wasNull() ? null : ftm;
		return new ChatMessage(rs.getLong("id"), rs.getLong("case_id"), rs.getInt("seq"),
				MessageRole.valueOf(rs.getString("role")), MessageKind.valueOf(rs.getString("kind")),
				rs.getString("content"), MessageStatus.valueOf(rs.getString("status")),
				json.tree(rs.getString("tool_calls_json")), firstToken, rs.getString("created_at"));
	}
}
