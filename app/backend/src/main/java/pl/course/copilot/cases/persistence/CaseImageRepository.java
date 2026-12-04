package pl.course.copilot.cases.persistence;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import pl.course.copilot.persistence.AppRead;

/** Read access to the reduced case images (written by {@link CaseRepository#insert}). */
@Repository
public class CaseImageRepository {

	/** The stored JPEG with its dimensions. */
	public record CaseImage(byte[] jpeg, int width, int height) {
	}

	private final JdbcClient reader;

	public CaseImageRepository(@AppRead JdbcClient reader) {
		this.reader = reader;
	}

	public Optional<CaseImage> find(long caseId) {
		return reader.sql("SELECT jpeg, width, height FROM case_images WHERE case_id = :id").param("id", caseId)
				.query((rs, n) -> new CaseImage(rs.getBytes(1), rs.getInt(2), rs.getInt(3))).optional();
	}

	public boolean exists(long caseId) {
		return reader.sql("SELECT count(*) FROM case_images WHERE case_id = :id").param("id", caseId)
				.query(Long.class).single() > 0;
	}
}
