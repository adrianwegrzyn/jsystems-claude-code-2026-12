package pl.course.copilot.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class AppPropertiesTest {

	@Configuration
	@EnableConfigurationProperties(AppProperties.class)
	static class TestConfig {
	}

	/** Loads the real application.yml; the repository .env import is neutralised so tests are hermetic. */
	private ApplicationContextRunner runner() {
		return new ApplicationContextRunner()
				.withInitializer(new ConfigDataApplicationContextInitializer())
				.withUserConfiguration(TestConfig.class)
				.withPropertyValues("spring.config.import=");
	}

	@Test
	void bindsAdrDefaults() {
		runner().run(ctx -> {
			assertThat(ctx).hasNotFailed();
			AppProperties p = ctx.getBean(AppProperties.class);
			assertThat(p.businessDate()).isEqualTo(LocalDate.of(2026, 7, 1));
			assertThat(p.limits().descriptionMinComplaint()).isEqualTo(10);
			assertThat(p.limits().descriptionMax()).isEqualTo(2000);
			assertThat(p.limits().chatMessageMax()).isEqualTo(2000);
			assertThat(p.limits().imageMaxBytes()).isEqualTo(10485760L);
			assertThat(p.limits().historyEntries()).isEqualTo(5);
			assertThat(p.image().maxEdgePx()).isEqualTo(1568);
			assertThat(p.image().jpegQuality()).isEqualTo(0.85);
			assertThat(p.jev().model()).isEqualTo("typesafe/jev-1.13");
			assertThat(p.jev().thresholds().j1()).isEqualTo(0.80);
			assertThat(p.jev().thresholds().j2()).isEqualTo(0.80);
			assertThat(p.jev().thresholds().j3()).isEqualTo(0.80);
			assertThat(p.jev().thresholds().j4()).isEqualTo(0.80);
			assertThat(p.timeouts().image()).isEqualTo(Duration.ofSeconds(20));
			assertThat(p.timeouts().jev()).isEqualTo(Duration.ofSeconds(15));
			assertThat(p.timeouts().agent()).isEqualTo(Duration.ofSeconds(25));
			assertThat(p.timeouts().chatFirstToken()).isEqualTo(Duration.ofSeconds(5));
			assertThat(p.timeouts().chatTotal()).isEqualTo(Duration.ofSeconds(60));
			assertThat(p.analytics().rowLimit()).isEqualTo(200);
			assertThat(p.analytics().queryTimeout()).isEqualTo(Duration.ofSeconds(5));
			assertThat(p.analytics().maxCorrections()).isEqualTo(2);
			assertThat(p.features().phase2()).isFalse();
			assertThat(p.features().phase3()).isFalse();
			assertThat(p.openrouter().baseUrl()).isEqualTo("https://openrouter.ai/api/v1");
			assertThat(p.openrouter().decisionsUrl()).isEqualTo("https://openrouter.ai/api/alpha/decisions");
			assertThat(p.db().path()).isEqualTo("./data/copilot.db");
			assertThat(p.sampleData().dir()).isEqualTo("../../course-materials/exercise-data");
		});
	}

	@Test
	void modelIdsDefaultToDotEnvExampleValueWhenLlmModelUnset() {
		runner().run(ctx -> {
			assertThat(ctx).hasNotFailed();
			AppProperties.Models m = ctx.getBean(AppProperties.class).models();
			String expected = System.getenv("LLM_MODEL") != null ? System.getenv("LLM_MODEL") : "openai/gpt-6-luna";
			assertThat(m.image()).isEqualTo(expected);
			assertThat(m.agent()).isEqualTo(expected);
			assertThat(m.analytics()).isEqualTo(expected);
			assertThat(m.imageReasoningEffort()).isEqualTo("low");
			assertThat(m.agentReasoningEffort()).isEqualTo("medium");
			assertThat(m.chatReasoningEffort()).isEqualTo("low");
			assertThat(m.analyticsReasoningEffort()).isEqualTo("low");
		});
	}

	@Test
	void modelIdsFollowLlmModelAndCanBeOverriddenIndividually() {
		runner().withPropertyValues("LLM_MODEL=vendor/base", "AGENT_MODEL=vendor/agent").run(ctx -> {
			assertThat(ctx).hasNotFailed();
			AppProperties.Models m = ctx.getBean(AppProperties.class).models();
			assertThat(m.image()).isEqualTo("vendor/base");
			assertThat(m.analytics()).isEqualTo("vendor/base");
			assertThat(m.agent()).isEqualTo("vendor/agent");
		});
	}

	@Test
	void invalidBusinessDateFailsBinding() {
		runner().withPropertyValues("app.business-date=2026-13-45")
				.run(ctx -> assertThat(ctx).hasFailed());
	}

	@Test
	void thresholdOutsideZeroExclusiveOneInclusiveFailsValidation() {
		runner().withPropertyValues("app.jev.thresholds.j1=0")
				.run(ctx -> assertThat(ctx).hasFailed());
		runner().withPropertyValues("app.jev.thresholds.j3=1.5")
				.run(ctx -> assertThat(ctx).hasFailed());
		runner().withPropertyValues("app.jev.thresholds.j4=1")
				.run(ctx -> assertThat(ctx).hasNotFailed());
	}
}
