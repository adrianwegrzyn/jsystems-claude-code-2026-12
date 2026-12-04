package pl.course.copilot.persistence.migration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.List;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import pl.course.copilot.persistence.CsvParser;

/**
 * V2: imports the five sample CSVs (ADR-004 D-004-1). The sample data directory is passed in by
 * Spring: this migration is registered as a bean (see {@code PersistenceConfig}) and Flyway's Boot
 * auto-configuration picks up {@code JavaMigration} beans.
 */
public class V2__Import_sample_data extends BaseJavaMigration {

	private enum Kind { INT, REAL, TEXT, NULLABLE_TEXT }

	private record Col(String name, Kind kind) {
	}

	private record Table(String name, List<Col> cols) {
	}

	private static final int BATCH_SIZE = 1000;

	/** Insert order respects the foreign keys. Columns follow schema.sql. */
	private static final List<Table> TABLES = List.of(
			new Table("products", List.of(new Col("id", Kind.INT), new Col("name", Kind.TEXT), new Col("category", Kind.TEXT),
					new Col("price", Kind.REAL), new Col("supplier", Kind.TEXT))),
			new Table("customers", List.of(new Col("id", Kind.INT), new Col("name", Kind.TEXT), new Col("country", Kind.TEXT),
					new Col("created_at", Kind.TEXT))),
			new Table("orders", List.of(new Col("id", Kind.INT), new Col("customer_id", Kind.INT), new Col("order_date", Kind.TEXT),
					new Col("status", Kind.TEXT))),
			new Table("order_items", List.of(new Col("id", Kind.INT), new Col("order_id", Kind.INT), new Col("product_id", Kind.INT),
					new Col("quantity", Kind.INT), new Col("unit_price", Kind.REAL))),
			new Table("complaints", List.of(new Col("id", Kind.INT), new Col("order_id", Kind.INT), new Col("product_id", Kind.INT),
					new Col("type", Kind.TEXT), new Col("reason_category", Kind.TEXT), new Col("created_at", Kind.TEXT),
					new Col("resolved_at", Kind.NULLABLE_TEXT), new Col("decision", Kind.TEXT),
					new Col("decision_source", Kind.TEXT))));

	private final Path sampleDataDir;

	public V2__Import_sample_data(Path sampleDataDir) {
		this.sampleDataDir = sampleDataDir.toAbsolutePath().normalize();
	}

	/** Fails fast with a message naming the environment variable. */
	public static void requireSampleDataDir(Path dir) {
		Path abs = dir.toAbsolutePath().normalize();
		if (!Files.isDirectory(abs.resolve("csv"))) {
			throw new IllegalStateException("Sample data directory not found: " + abs
					+ ". Set APP_SAMPLE_DATA_DIR to the folder that contains schema.sql and csv/.");
		}
	}

	@Override
	public void migrate(Context context) throws Exception {
		requireSampleDataDir(sampleDataDir);
		Connection connection = context.getConnection();
		for (Table table : TABLES) {
			importTable(connection, table);
		}
	}

	private void importTable(Connection connection, Table table) throws IOException, SQLException {
		Path file = sampleDataDir.resolve("csv").resolve(table.name() + ".csv");
		List<List<String>> records = CsvParser.parse(Files.readString(file, StandardCharsets.UTF_8));
		List<String> header = records.get(0);
		List<String> expected = table.cols().stream().map(Col::name).toList();
		if (!header.equals(expected)) {
			throw new IllegalStateException("Unexpected header in " + file + ": " + header + ", expected " + expected);
		}
		int dataRows = records.size() - 1;

		String sql = "INSERT INTO " + table.name() + " (" + String.join(", ", expected) + ") VALUES ("
				+ String.join(", ", expected.stream().map(c -> "?").toList()) + ")";
		try (PreparedStatement ps = connection.prepareStatement(sql)) {
			int pending = 0;
			for (List<String> row : records.subList(1, records.size())) {
				if (row.size() != expected.size()) {
					throw new IllegalStateException("Wrong field count in " + file + ": " + row);
				}
				for (int i = 0; i < expected.size(); i++) {
					bind(ps, i + 1, table.cols().get(i).kind(), row.get(i));
				}
				ps.addBatch();
				if (++pending == BATCH_SIZE) {
					ps.executeBatch();
					pending = 0;
				}
			}
			if (pending > 0) {
				ps.executeBatch();
			}
		}

		try (Statement st = connection.createStatement();
				ResultSet rs = st.executeQuery("SELECT count(*) FROM " + table.name())) {
			rs.next();
			long actual = rs.getLong(1);
			if (actual != dataRows) {
				throw new IllegalStateException("Row count mismatch for " + table.name() + ": table has " + actual
						+ ", CSV has " + dataRows);
			}
		}
	}

	private static void bind(PreparedStatement ps, int index, Kind kind, String value) throws SQLException {
		switch (kind) {
			case INT -> ps.setLong(index, Long.parseLong(value));
			case REAL -> ps.setDouble(index, Double.parseDouble(value));
			case TEXT -> ps.setString(index, value);
			case NULLABLE_TEXT -> {
				if (value.isEmpty()) {
					ps.setNull(index, Types.VARCHAR);
				} else {
					ps.setString(index, value);
				}
			}
		}
	}
}
