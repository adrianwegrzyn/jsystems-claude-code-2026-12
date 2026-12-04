package pl.course.copilot.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(classes = PersistenceITConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class FreshDatabaseIT {

	@TempDir
	static Path tmp;

	@DynamicPropertySource
	static void props(DynamicPropertyRegistry registry) {
		registry.add("app.db.path", () -> tmp.resolve("fresh.db").toString());
	}

	@Autowired
	JdbcClient jdbc;

	@Test
	void sampleTablesHoldExactlyTheCsvRowCounts() {
		assertThat(count("products")).isEqualTo(60);
		assertThat(count("customers")).isEqualTo(800);
		assertThat(count("orders")).isEqualTo(5042);
		assertThat(count("order_items")).isEqualTo(6880);
		assertThat(count("complaints")).isEqualTo(435);
	}

	@Test
	void flywayAppliedV1ToV4Successfully() {
		List<String> versions = jdbc
				.sql("SELECT version FROM flyway_schema_history WHERE success = 1 AND version IS NOT NULL ORDER BY installed_rank")
				.query(String.class).list();
		assertThat(versions).containsExactly("1", "2", "3", "4");
	}

	@Test
	void applicationTablesExist() {
		List<String> tables = jdbc.sql("SELECT name FROM sqlite_master WHERE type = 'table'").query(String.class).list();
		assertThat(tables).contains("cases", "case_images", "stage_runs", "case_messages");
	}

	@Test
	void emptyResolvedAtIsStoredAsNull() {
		long nulls = jdbc.sql("SELECT count(*) FROM complaints WHERE resolved_at IS NULL").query(Long.class).single();
		long empties = jdbc.sql("SELECT count(*) FROM complaints WHERE resolved_at = ''").query(Long.class).single();
		assertThat(nulls).isPositive();
		assertThat(empties).isZero();
	}

	private long count(String table) {
		return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single();
	}
}
