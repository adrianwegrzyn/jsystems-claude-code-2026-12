package pl.course.copilot.persistence;

import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcClientAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import pl.course.copilot.config.AppProperties;
import pl.course.copilot.sampledata.SampleDataRepository;

/**
 * Narrow context for persistence integration tests: only the persistence beans, Flyway and JDBC
 * auto-configuration. It keeps these tests independent of the LLM and web layers.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AppProperties.class)
@Import({ PersistenceConfig.class, SampleDataRepository.class })
@ImportAutoConfiguration({
		DataSourceAutoConfiguration.class,
		DataSourceTransactionManagerAutoConfiguration.class,
		JdbcTemplateAutoConfiguration.class,
		JdbcClientAutoConfiguration.class,
		FlywayAutoConfiguration.class })
public class PersistenceITConfig {
}
