package pl.course.copilot.persistence;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.sql.DataSource;

import org.flywaydb.core.api.migration.JavaMigration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.zaxxer.hikari.HikariDataSource;

import pl.course.copilot.persistence.migration.V2__Import_sample_data;
import pl.course.copilot.config.AppProperties;

/**
 * SQLite data sources (ADR-004 section 3.1). The writer (pool of 1) is primary and used by Flyway;
 * the app read data source (pool of 4) is opened read-only through the SQLite open mode
 * ({@code open_mode=1}, SQLITE_OPEN_READONLY), never through {@code Connection.setReadOnly}.
 * sqlite-jdbc is a runtime-scope dependency, so settings are passed as JDBC URL parameters.
 */
@Configuration(proxyBeanMethods = false)
public class PersistenceConfig {

	@Bean(destroyMethod = "close")
	@Primary
	HikariDataSource writerDataSource(AppProperties props) {
		Path file = dbFile(props);
		try {
			Path parent = file.getParent();
			if (parent != null) {
				Files.createDirectories(parent);
			}
		} catch (IOException e) {
			throw new UncheckedIOException("Cannot create the database folder for " + file, e);
		}
		return pool("writer", url(file) + "?journal_mode=WAL&busy_timeout=5000&foreign_keys=on", 1, false);
	}

	@Bean(destroyMethod = "close")
	HikariDataSource appReadDataSource(AppProperties props) {
		// open_mode=1 is SQLITE_OPEN_READONLY; no journal_mode (cannot change it read-only)
		return pool("app-read", url(dbFile(props)) + "?open_mode=1&busy_timeout=5000", 4, true);
	}

	@Bean
	@Primary
	JdbcClient jdbcClient(DataSource writerDataSource) {
		return JdbcClient.create(writerDataSource);
	}

	@Bean
	@AppRead
	JdbcClient appReadJdbcClient(@org.springframework.beans.factory.annotation.Qualifier("appReadDataSource") DataSource appReadDataSource) {
		return JdbcClient.create(appReadDataSource);
	}

	/** Flyway's Boot auto-configuration registers every {@link JavaMigration} bean; this one needs the data dir. */
	@Bean
	JavaMigration importSampleData(AppProperties props) {
		Path dir = Path.of(props.sampleData().dir());
		V2__Import_sample_data.requireSampleDataDir(dir);
		return new V2__Import_sample_data(dir);
	}

	private static Path dbFile(AppProperties props) {
		return Path.of(props.db().path()).toAbsolutePath().normalize();
	}

	private static String url(Path file) {
		return "jdbc:sqlite:" + file.toString().replace('\\', '/');
	}

	private static HikariDataSource pool(String name, String jdbcUrl, int size, boolean readOnly) {
		HikariDataSource ds = new HikariDataSource();
		ds.setPoolName("sqlite-" + name);
		ds.setJdbcUrl(jdbcUrl);
		ds.setMaximumPoolSize(size);
		ds.setMinimumIdle(size);
		ds.setReadOnly(readOnly);
		return ds;
	}
}
