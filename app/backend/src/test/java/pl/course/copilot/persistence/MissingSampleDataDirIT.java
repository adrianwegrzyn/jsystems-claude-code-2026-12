package pl.course.copilot.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

class MissingSampleDataDirIT {

	@TempDir
	Path tmp;

	@Test
	void startupFailsNamingTheEnvironmentVariable() {
		Path missing = tmp.resolve("no-such-folder");
		var app = new SpringApplicationBuilder(PersistenceITConfig.class)
				.web(WebApplicationType.NONE)
				.properties("spring.config.import=");

		Throwable failure = null;
		try {
			// command-line arguments override application.yml (builder properties would not)
			app.run("--app.db.path=" + tmp.resolve("missing.db"), "--app.sample-data.dir=" + missing).close();
		} catch (Throwable t) {
			failure = t;
		}

		assertThat(failure).as("startup must fail").isNotNull();
		Throwable root = failure;
		while (root.getCause() != null) {
			root = root.getCause();
		}
		assertThat(root.getMessage()).contains("APP_SAMPLE_DATA_DIR");
		assertThat(root.getMessage()).contains(missing.toAbsolutePath().toString());
	}
}
