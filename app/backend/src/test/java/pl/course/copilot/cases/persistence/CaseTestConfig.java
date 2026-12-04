package pl.course.copilot.cases.persistence;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import pl.course.copilot.cases.decision.CaseDecisionController;
import pl.course.copilot.cases.decision.FinalDecisionService;
import pl.course.copilot.cases.view.CaseQueryController;
import pl.course.copilot.cases.view.CaseViewAssembler;
import pl.course.copilot.common.ApiExceptionHandler;
import pl.course.copilot.config.AppProperties;
import pl.course.copilot.persistence.PersistenceConfig;
import pl.course.copilot.sampledata.OrderController;
import pl.course.copilot.sampledata.OrderLookupService;
import pl.course.copilot.sampledata.SampleDataRepository;

/**
 * Narrow web context for the T14 integration tests: persistence, the case and order beans, the error
 * handler and Boot auto-configuration (web server, Jackson, Flyway). It does not load the LLM, pipeline
 * or chat beans, so the tests do not depend on other packages.
 */
@SpringBootConfiguration
@EnableAutoConfiguration
@EnableConfigurationProperties(AppProperties.class)
@Import({ PersistenceConfig.class, SampleDataRepository.class, ApiExceptionHandler.class, JsonColumns.class,
		WriterTransactions.class, CaseRepository.class, StageRunRepository.class, ChatMessageRepository.class,
		CaseImageRepository.class, OrderLookupService.class, OrderController.class, CaseViewAssembler.class,
		CaseQueryController.class, FinalDecisionService.class, CaseDecisionController.class })
public class CaseTestConfig {

	/** Settable clock so that timestamps are deterministic. */
	public static final class MutableClock extends Clock {

		private volatile Instant now = Instant.parse("2099-01-02T10:00:00.123Z");

		public void set(Instant instant) {
			this.now = instant;
		}

		@Override
		public ZoneId getZone() {
			return ZoneOffset.UTC;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return now;
		}
	}

	@Bean
	MutableClock clock() {
		return new MutableClock();
	}
}
