package pl.course.copilot.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;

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
class ReadOnlyAppDataSourceIT {

	@TempDir
	static Path tmp;

	@DynamicPropertySource
	static void props(DynamicPropertyRegistry registry) {
		registry.add("app.db.path", () -> tmp.resolve("readonly.db").toString());
	}

	@Autowired
	@AppRead
	JdbcClient readJdbc;

	@Test
	void selectWorks() {
		assertThat(readJdbc.sql("SELECT count(*) FROM products").query(Long.class).single()).isEqualTo(60);
	}

	@Test
	void insertFailsWithReadOnlyError() {
		assertThatThrownBy(() -> readJdbc
				.sql("INSERT INTO products(id, name, category, price, supplier) VALUES (9999, 'x', 'y', 1.0, 'z')").update())
				.hasMessageContaining("readonly");
	}

	@Test
	void createTableFails() {
		assertThatThrownBy(() -> readJdbc.sql("CREATE TABLE should_not_exist (id INTEGER)").update())
				.hasMessageContaining("readonly");
	}
}
