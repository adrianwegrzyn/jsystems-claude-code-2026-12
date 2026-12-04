package pl.course.copilot.cases.persistence;

import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** UTC system clock; repositories take their timestamps from it, never from {@code Instant.now()}. */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

	@Bean
	@ConditionalOnMissingBean(Clock.class)
	Clock clock() {
		return Clock.systemUTC();
	}
}
