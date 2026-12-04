package pl.course.copilot.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** TAC-003-03: no system clock inside the rules package. */
class NoSystemClockTest {

	@Test
	void rulesSourcesDoNotReadTheSystemClock() throws IOException {
		Path dir = Path.of("src/main/java/pl/course/copilot/rules");
		assertThat(dir).isDirectory();
		List<String> forbidden = List.of("LocalDate.now(", "Instant.now(", "Clock.systemDefaultZone(", "LocalDateTime.now(",
				"System.currentTimeMillis(");
		try (Stream<Path> files = Files.walk(dir)) {
			for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
				String content = Files.readString(file);
				for (String token : forbidden) {
					assertThat(content).as("%s in %s", token, file).doesNotContain(token);
				}
			}
		}
	}
}
