package pl.course.copilot.llm;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import pl.course.copilot.config.AppProperties;
import pl.course.copilot.llm.client.JevClient;
import pl.course.copilot.llm.client.ModelCallLogger;
import pl.course.copilot.llm.client.OpenRouterChatClient;
import pl.course.copilot.llm.preflight.PreflightCheck;

@Configuration(proxyBeanMethods = false)
public class LlmConfig {

	@Bean
	ModelCallLogger modelCallLogger() {
		return new ModelCallLogger();
	}

	@Bean
	OpenRouterChatClient openRouterChatClient(AppProperties props, ModelCallLogger logger) {
		return new OpenRouterChatClient(props, logger);
	}

	@Bean
	JevClient jevClient(AppProperties props, ModelCallLogger logger) {
		return new JevClient(props, logger);
	}

	/**
	 * Fails application start (any Spring context) when the preflight fails. Steps (a)-(c) always run; the paid live
	 * calls (d) can be skipped with app.preflight.startup-live-calls=false (Failsafe, where the launcher listener ran
	 * them already).
	 */
	@Bean
	InitializingBean preflightAtStartup(AppProperties props,
			@Value("${app.preflight.startup-live-calls:true}") boolean liveCalls) {
		return () -> new PreflightCheck(props).run(liveCalls);
	}
}
