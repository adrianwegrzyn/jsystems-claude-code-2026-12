package pl.course.copilot.cases.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** TAC-004-02: no main-code SQL writes to the sample tables (only the V2 import and V1 schema may). */
class NoSampleTableWritesTest {

	static final Pattern WRITE = Pattern.compile(
			"(?is)\\b(INSERT\\s+(OR\\s+\\w+\\s+)?INTO|UPDATE|DELETE\\s+FROM)\\s+\"?(customers|products|orders|order_items|complaints)\\b");

	@Test
	void patternDetectsWrites() {
		assertThat(WRITE.matcher("insert into orders (id) values (1)").find()).isTrue();
		assertThat(WRITE.matcher("INSERT OR REPLACE INTO products(id)").find()).isTrue();
		assertThat(WRITE.matcher("UPDATE\n  complaints SET type = 'x'").find()).isTrue();
		assertThat(WRITE.matcher("DELETE FROM order_items").find()).isTrue();
		assertThat(WRITE.matcher("SELECT * FROM orders o").find()).isFalse();
		assertThat(WRITE.matcher("UPDATE cases SET status = 'x'").find()).isFalse();
		assertThat(WRITE.matcher("INSERT INTO case_messages(x)").find()).isFalse();
	}

	@Test
	void mainSourcesNeverWriteToSampleTables() throws IOException {
		Path root = Path.of("src", "main");
		assertThat(root).isDirectory();
		List<String> offenders = new ArrayList<>();
		try (Stream<Path> files = Files.walk(root)) {
			for (Path file : files.filter(Files::isRegularFile).toList()) {
				String normalized = file.toString().replace('\\', '/');
				if (normalized.contains("/persistence/migration/") || normalized.contains("/db/migration/V1__")
						|| normalized.contains("/db/migration/V2__")) {
					continue;
				}
				if (!normalized.endsWith(".java") && !normalized.endsWith(".sql")) {
					continue;
				}
				String text = Files.readString(file, StandardCharsets.UTF_8);
				if (WRITE.matcher(text).find()) {
					offenders.add(normalized);
				}
			}
		}
		assertThat(offenders).as("files with writes to sample tables").isEmpty();
	}
}
