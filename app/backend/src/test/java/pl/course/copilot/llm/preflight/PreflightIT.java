package pl.course.copilot.llm.preflight;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import pl.course.copilot.config.AppProperties;
import pl.course.copilot.llm.TestAppProperties;

class PreflightIT {

	@Test
	void unknownJevModelFailsAndNamesPropertyAndId() {
		AppProperties props = TestAppProperties.load("app.jev.model=typesafe/does-not-exist");
		assertThatThrownBy(() -> new PreflightCheck(props).run(false))
				.isInstanceOf(PreflightException.class)
				.hasMessageContaining("JEV_MODEL")
				.hasMessageContaining("typesafe/does-not-exist");
	}

	@Test
	void unknownImageModelFailsAndNamesPropertyAndId() {
		AppProperties props = TestAppProperties.load("app.models.image=vendor/does-not-exist");
		assertThatThrownBy(() -> new PreflightCheck(props).run(false))
				.isInstanceOf(PreflightException.class)
				.hasMessageContaining("IMAGE_MODEL")
				.hasMessageContaining("vendor/does-not-exist");
	}

	@Test
	void emptyKeyFailsBeforeAnyNetworkCall() {
		// unreachable base URL: a network attempt would produce a different message
		AppProperties props = TestAppProperties.load("app.openrouter.api-key=",
				"app.openrouter.base-url=http://localhost:1/api/v1");
		assertThatThrownBy(() -> new PreflightCheck(props).run(true))
				.isInstanceOf(PreflightException.class)
				.hasMessageContaining("OPENROUTER_API_KEY");
	}

	@Test
	void configuredModelsPassStepsAToC() {
		AppProperties props = TestAppProperties.load();
		new PreflightCheck(props).run(false);
		assertThat(props.models().image()).isNotBlank();
	}
}
