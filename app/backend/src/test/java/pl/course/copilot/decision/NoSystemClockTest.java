package pl.course.copilot.decision;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** TAC-003-03: the decision package reads no clock and stays free of web, JDBC and llm dependencies. */
class NoSystemClockTest {

	private static final Path SOURCES = Path.of("src/main/java/pl/course/copilot/decision");

	private static final List<String> FORBIDDEN = List.of("LocalDate.now(", "LocalDateTime.now(", "Instant.now(",
			"ZonedDateTime.now(", "OffsetDateTime.now(", "Clock.system", "System.currentTimeMillis", "System.nanoTime",
			"org.springframework.web", "java.sql", "org.springframework.jdbc", "pl.course.copilot.llm");

	@Test
	void decisionSourcesAreClockAndIoFree() throws IOException {
		try (Stream<Path> files = Files.walk(SOURCES)) {
			List<Path> java = files.filter(f -> f.toString().endsWith(".java")).toList();
			assertThat(java).isNotEmpty();
			for (Path f : java) {
				String text = Files.readString(f);
				for (String bad : FORBIDDEN) {
					assertThat(text).as(f + " must not contain " + bad).doesNotContain(bad);
				}
			}
		}
	}
}
