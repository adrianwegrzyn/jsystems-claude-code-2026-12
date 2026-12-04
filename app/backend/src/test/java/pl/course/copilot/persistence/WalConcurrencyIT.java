package pl.course.copilot.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(classes = PersistenceITConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class WalConcurrencyIT {

	@TempDir
	static Path tmp;

	@DynamicPropertySource
	static void props(DynamicPropertyRegistry registry) {
		registry.add("app.db.path", () -> tmp.resolve("wal.db").toString());
	}

	@Autowired
	JdbcClient writeJdbc;

	@Autowired
	@AppRead
	JdbcClient readJdbc;

	@Autowired
	PlatformTransactionManager txManager;

	private static final String INSERT_CASE = """
			INSERT INTO cases(status, case_type, reason_category, form_json, order_verification, differences_json,
			                  purchase_date_effective, business_date, created_at, updated_at)
			VALUES ('PROCESSING', 'RETURN', 'CHANGED_MIND', '{}', 'NOT_PROVIDED', '[]',
			        '2026-06-01', '2026-07-01', '2026-07-01T10:00:00.000Z', '2026-07-01T10:00:00.000Z')
			""";

	@Test
	void readProceedsDuringUncommittedWriteAndSeesRowAfterCommit() {
		var tx = new TransactionTemplate(txManager);
		tx.executeWithoutResult(status -> {
			writeJdbc.sql(INSERT_CASE).update();

			Instant start = Instant.now();
			long visible = readJdbc.sql("SELECT count(*) FROM cases").query(Long.class).single();
			Duration took = Duration.between(start, Instant.now());

			assertThat(took).isLessThan(Duration.ofSeconds(1));
			assertThat(visible).isZero();
		});

		assertThat(readJdbc.sql("SELECT count(*) FROM cases").query(Long.class).single()).isEqualTo(1);
	}
}
