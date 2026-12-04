package pl.course.copilot.analytics.guard;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SelectGuardTest {

	private final SelectGuard guard = new SelectGuard();

	private void assertAccepted(String sql) {
		GuardResult r = guard.check(sql);
		assertThat(r.accepted()).as("should accept: %s (reason %s)", sql, r.reason()).isTrue();
		assertThat(r.reason()).isNull();
	}

	private GuardResult assertRejected(String sql) {
		GuardResult r = guard.check(sql);
		assertThat(r.accepted()).as("should reject: %s", sql).isFalse();
		assertThat(r.reason()).isNotBlank();
		return r;
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"SELECT 1",
			"select * from orders",
			"SELECT * FROM orders;",
			"SELECT * FROM orders ;  \n\t ",
			"SELECT * FROM complaints WHERE reason_category = 'update'",
			"SELECT 'a;b' AS x",
			"SELECT 'it''s; DROP' AS x",
			"SELECT \"delete\" FROM orders",
			"SELECT [delete] FROM orders",
			"SELECT `drop` FROM orders",
			"SELECT 1 /* ; */",
			"SELECT 1 -- ; comment",
			"SELECT * FROM v_cases",
			"SELECT 1 AS update_count",
			"SELECT created_at, replaced_by FROM orders",
			"WITH x AS (SELECT 1 AS a) SELECT a FROM x",
			"WITH RECURSIVE c(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM c WHERE n < 5) SELECT n FROM c",
			"with a as (select 1 as v), b as materialized (select (2) as w) select v, w from a, b",
			"WITH x(a, b) AS NOT MATERIALIZED (SELECT 1, 2) SELECT * FROM x",
			"SELECT 1 /* unrelated */ ; "
	})
	void accepts(String sql) {
		assertAccepted(sql);
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"INSERT INTO orders VALUES (1)",
			"UPDATE orders SET x = 1",
			"DELETE FROM orders",
			"DROP TABLE orders",
			"ALTER TABLE orders ADD c INT",
			"CREATE TABLE t(a)",
			"ATTACH DATABASE 'x' AS y",
			"PRAGMA table_info(orders)",
			"VACUUM",
			"REINDEX",
			"ANALYZE",
			"BEGIN",
			"COMMIT",
			"ROLLBACK",
			"SAVEPOINT a",
			"RELEASE a",
			"DETACH y",
			"SELECT 1; DROP TABLE x",
			"SELECT 1;;",
			"SELECT 1; SELECT 2",
			"SELECT 1 -- ; \nDROP TABLE x",
			"SELECT 1 /* a */ ; /* b */ DROP TABLE x",
			"WITH x AS (SELECT 1) DELETE FROM orders",
			"with x as (select 1) update orders set a = 1",
			"WITH x AS (SELECT 1) INSERT INTO orders SELECT * FROM x",
			"WITH x AS (SELECT 1)",
			"SELECT load_extension('x')",
			"SELECT LOAD_EXTENSION ('x')",
			"SELECT readfile('x')",
			"SELECT writefile('x', 'y')",
			"SELECT edit('x')",
			"SELECT fts3_tokenizer('x')",
			"SELECT * FROM cases",
			"SELECT * FROM \"cases\"",
			"SELECT * FROM [cases]",
			"SELECT * FROM `Case_Messages`",
			"SELECT * FROM 'cases'",
			"SELECT * FROM main.case_images",
			"SELECT * FROM stage_runs",
			"SELECT * FROM analytics_sessions",
			"SELECT * FROM analytics_messages",
			"SELECT * FROM sql_audit_log",
			"SELECT * FROM sqlite_master",
			"SELECT * FROM sqlite_schema",
			"SELECT * FROM SQLITE_SCHEMA",
			"SELECT 1 /* unterminated",
			"SELECT 'unterminated",
			"SELECT \"unterminated",
			"SELECT [unterminated",
			"SELECT replace('abc', 'a', 'b')",
			"SELECT 1 WHERE x IN (SELECT 1 UNION SELECT 2) ; DELETE"
	})
	void rejects(String sql) {
		assertRejected(sql);
	}

	@Test
	void rejectsEmptyAndWhitespaceOnly() {
		assertRejected("");
		assertRejected("   \n\t ");
		assertRejected(null);
		assertRejected("-- only a comment");
		assertRejected(";");
	}

	@Test
	void acceptsExactly5000CharactersAndRejects5001() {
		String base = "SELECT '";
		String tail = "'";
		String ok = base + "a".repeat(5000 - base.length() - tail.length()) + tail;
		assertThat(ok).hasSize(5000);
		assertAccepted(ok);
		GuardResult r = assertRejected(ok + " ");
		assertThat(r.reason()).contains("5000");
	}

	@Test
	void replaceFunctionIsRejectedBecauseReplaceIsOnTheKeywordList() {
		assertThat(assertRejected("SELECT REPLACE(name, 'a', 'b') FROM products").reason()).contains("REPLACE");
	}

	@Test
	void reasonsNameTheOffendingTokenInPolish() {
		assertThat(assertRejected("DROP TABLE x").reason()).isEqualTo("Niedozwolone słowo kluczowe: DROP");
		assertThat(assertRejected("SELECT * FROM \"cases\"").reason()).isEqualTo("Niedozwolona tabela: cases");
		assertThat(assertRejected("SELECT 1; SELECT 2").reason())
				.isEqualTo("Dozwolone jest tylko jedno zapytanie SELECT");
		assertThat(assertRejected("SELECT load_extension('x')").reason())
				.isEqualTo("Niedozwolona funkcja: load_extension");
		assertThat(assertRejected("PRAGMA x").reason()).isEqualTo("Niedozwolone słowo kluczowe: PRAGMA");
		assertThat(assertRejected("SELECT 1 /* x").reason()).contains("komentarz");
		assertThat(assertRejected("").reason()).contains("puste");
		assertThat(assertRejected("WITH x AS (SELECT 1) DELETE FROM orders").reason()).contains("DELETE");
	}

	@Test
	void singleQuotedLiteralEqualToDeniedTableIsRejectedBecauseSqliteReadsItAsAnIdentifierInFrom() {
		assertRejected("SELECT * FROM orders, 'cases'");
		assertAccepted("SELECT 'cases are open' AS label");
	}

	@Test
	void quotedKeywordIsNotAKeywordButQuotedDeniedTableIsDenied() {
		assertAccepted("SELECT \"update\" FROM orders");
		assertRejected("SELECT x FROM \"sql_audit_log\"");
	}

	@Test
	void commentContentNeverCountsAsTokens() {
		assertAccepted("SELECT 1 /* DROP TABLE cases; load_extension( */");
		assertAccepted("SELECT 1 -- DROP\n");
	}
}
