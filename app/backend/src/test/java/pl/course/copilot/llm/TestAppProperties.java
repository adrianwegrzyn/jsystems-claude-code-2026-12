package pl.course.copilot.llm;

import java.util.concurrent.atomic.AtomicReference;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import pl.course.copilot.config.AppProperties;

/** Binds the real application.yml plus the process environment (no web app, no .env import). */
public final class TestAppProperties {

	@Configuration
	@EnableConfigurationProperties(AppProperties.class)
	static class Config {
	}

	private TestAppProperties() {
	}

	public static AppProperties load(String... overrides) {
		AtomicReference<AppProperties> ref = new AtomicReference<>();
		new ApplicationContextRunner()
				.withInitializer(new ConfigDataApplicationContextInitializer())
				.withUserConfiguration(Config.class)
				.withPropertyValues("spring.config.import=")
				.withPropertyValues(overrides)
				.run(ctx -> {
					if (ctx.getStartupFailure() != null) {
						throw new IllegalStateException("AppProperties binding failed", ctx.getStartupFailure());
					}
					ref.set(ctx.getBean(AppProperties.class));
				});
		return ref.get();
	}
}
