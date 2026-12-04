package pl.course.copilot.llm.preflight;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

import pl.course.copilot.BackendApplication;

class StartupWithoutKeyIT {

	@Test
	void missingKeyFailsStartupNamingTheVariable() {
		assertThatThrownBy(() -> new SpringApplicationBuilder(BackendApplication.class)
				.web(WebApplicationType.NONE)
				.properties("spring.config.import=", "spring.main.banner-mode=off")
				.run("--app.openrouter.api-key="))
				.satisfies(ex -> {
					Throwable root = ex;
					while (root.getCause() != null) {
						root = root.getCause();
					}
					assertThat(root).isInstanceOf(PreflightException.class);
					assertThat(root.getMessage()).contains("OPENROUTER_API_KEY");
				});
	}
}
