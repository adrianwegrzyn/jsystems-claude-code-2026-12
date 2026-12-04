# Brief hsdc-T03 — Persistence and sample data

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T03 · GitHub issue #8 |
| Worker | Claude Code subagent, Sonnet 5.5 |
| Runs in parallel with | **T04** (`pl.course.copilot.common/**`, `config/ConfigController*`) and **T05** (`pl.course.copilot.llm/**`, preflight). Do not touch their files. |
| Shell | Bash (Git Bash). Maven: `./mvnw` inside `app/`. Repository root: `d:\projects\jsystems-claude-code-2026-12` — use absolute paths. |

## Goal and observable outcome
A fresh SQLite file at `app.db.path` gets Flyway migrations V1–V4 on startup; the sample tables hold exactly the CSV row counts (products 60, customers 800, orders 5042, order_items 6880, complaints 435); a writer pool of 1 and a read-only pool of 4 exist; reads proceed during a write (WAL); a missing sample-data directory fails startup with a message naming `APP_SAMPLE_DATA_DIR`.

## Specification (read these sections; they are the source of truth)
`docs/ADR/004-persistence.md` §3.1, §3.2 (V1–V4 only; V5 is T27), §3.3, §4 (all tables except Phase 2), §5 (`SampleDataRepository` only), D-004-1, D-004-3, §8 rows for this area. `docs/ADR/000-main-architecture.md` §7 (`APP_DB_PATH`, `APP_SAMPLE_DATA_DIR`).

## Facts already verified (research T01a, see `docs/.agent-briefs/hsdc-T01a-backend-research.md` Q6, Q7)
- Flyway 12.11 (Boot-managed): SQLite support is built into `flyway-core`; no `flyway-database-*` module needed. Java migrations extend `BaseJavaMigration`, live in package `db.migration` (`src/main/java/db/migration/V2__Import_sample_data.java`), and use `context.getConnection()`. No `BEGIN`/`COMMIT` inside migrations.
- sqlite-jdbc 3.53: `SQLiteConfig.setReadOnly(true)` opens read-only; `setJournalMode(SQLiteConfig.JournalMode.WAL)`, `setBusyTimeout(5000)`, `enforceForeignKeys(true)`. **Never call `Connection.setReadOnly`** on an open sqlite connection (ADR-004 §3.1).
- Two independent `HikariDataSource` beans on the same file are supported.

## Current state you build on (from T02)
`app/backend` is a Spring Boot 4.2.0 app, base package `pl.course.copilot`. `application.yml` has `app.db.path` (default `./data/copilot.db`, relative to `app/backend`) and `app.sample-data.dir` (default `../../course-materials/exercise-data`) bound in `pl.course.copilot.config.AppProperties`, and **excludes the DataSource, Flyway and JdbcClient auto-configurations with a `# removed in T03` comment**. Read `application.yml` and `AppProperties` before starting.

## Design decisions (fixed by the orchestrator)
- Package `pl.course.copilot.persistence`: `PersistenceConfig` defines
  - `writerDataSource` (`@Primary`, Hikari `maximumPoolSize=1`, WAL, busy_timeout 5000, foreign keys on) — Flyway uses it;
  - `appReadDataSource` (Hikari `maximumPoolSize=4`, `SQLiteConfig` read-only open mode, busy_timeout 5000);
  - `JdbcClient` beans: the primary one on the writer, and one qualified with a custom annotation `@AppRead` (defined in `persistence`) on the read data source.
  - Before Flyway runs, create the parent directory of `app.db.path` if missing.
- Remove the auto-configuration exclusions from `application.yml` if Boot's auto-config backs off for your beans; keep an exclusion only where needed, and explain it in a YAML comment. You may edit `application.yml` **only** for persistence keys and that exclusion.
- V1 copies `course-materials/exercise-data/schema.sql` table definitions exactly (same names, columns, types). V2 (Java) reads the 5 CSVs from `app.sample-data.dir`/csv with a small RFC 4180 parser (quoted fields, embedded commas, empty `resolved_at` → NULL), inserts in batches, and fails if any table's row count differs from the CSV data-line count. The migration needs `app.sample-data.dir`: pass it to Flyway through Spring (e.g. register the migration as a bean via a `FlywayConfigurationCustomizer` / `javaMigrations`, or Flyway placeholders) — your choice, explain it. If the directory is missing, fail with: `Sample data directory not found: <abs path>. Set APP_SAMPLE_DATA_DIR to the folder that contains schema.sql and csv/.`
- V3 indexes and V4 application tables exactly as ADR-004 §3.2/§4 (`cases`, `case_images`, `stage_runs`, `case_messages` with the listed indexes).
- `pl.course.copilot.sampledata.SampleDataRepository` (on `@AppRead`): `findOrder(id)` (order + items + product names/categories + customer country), `findCustomerHistory(customerId)` (historical `complaints` plus app `cases`, newest first, each entry: date, productName, type, decision, source `HISTORICAL`|`APP_CASE`), `findProductByName(name)`, `listProducts()`. Plain records in `sampledata` for the results; use `String` codes for enum-like values (T04 creates the shared enums in parallel; T14 maps them later).

## Steps (failing tests first)
1. Write the ITs (Failsafe, `*IT`, real SQLite temp file per test class via `@DynamicPropertySource` setting `app.db.path` to a `@TempDir` file; real sample data directory `../../course-materials/exercise-data`):
   - `FreshDatabaseIT`: counts 60/800/5042/6880/435; `flyway_schema_history` has V1–V4 successful.
   - `ReadOnlyAppDataSourceIT`: an `INSERT` through the `@AppRead` `JdbcClient` fails with an SQLite read-only error; a `SELECT` works.
   - `WalConcurrencyIT`: inside an open writer transaction that inserted a row into `cases` (not yet committed), a read through `@AppRead` completes within 1 s and does not see the row; after commit it does.
   - `MissingSampleDataDirIT`: starting a context (e.g. `SpringApplicationBuilder` or `ApplicationContextRunner` with the persistence config) with `app.sample-data.dir` pointing to a nonexistent folder fails, and the root-cause message contains `APP_SAMPLE_DATA_DIR`.
   - `SampleDataRepositoryIT`: `findOrder` for an order with 1, 2 and 3 items (find the ids with a read-only SQL query on the CSVs or the migrated DB; record the query in a test comment), unknown id → empty; `findCustomerHistory` newest first.
   - Unit test `CsvParserTest` (Surefire) for quoting, embedded commas and empty fields.
   Run them and record that they fail for the expected reason (classes/migrations missing).
2. Implement until green.
3. `./mvnw verify` in `app/` green (the build fails on any skipped test). Record counts.
4. Startup check: `./mvnw -pl backend spring-boot:run` with `APP_DB_PATH` set to a temp file outside the repo; confirm `Started`, `GET /actuator/health` UP, and that the file exists with the 5 tables populated (`SELECT count(*)` via a tiny JDBC or `sqlite3` if available — do not install tools). Stop the process.

## Editable files
`app/backend/src/main/java/pl/course/copilot/persistence/**`, `app/backend/src/main/java/pl/course/copilot/sampledata/**`, `app/backend/src/main/java/db/migration/**`, `app/backend/src/main/resources/db/migration/**`, `app/backend/src/main/resources/application.yml` (persistence keys and the exclusion only), matching test folders under `app/backend/src/test/java/pl/course/copilot/{persistence,sampledata}/**` and `app/backend/src/test/java/db/migration/**`.
**Not** `pom.xml` (all needed dependencies are already there; if one is missing, stop and report), not `common/**`, not `llm/**`, not `config/**`.

## May read
The ADR sections above, `app/AGENTS.md`, `app/backend/**`, and exactly these data files: `course-materials/exercise-data/schema.sql`, `course-materials/exercise-data/csv/*.csv`. Nothing else under `course-materials/`.

## Forbidden
Git writes; skipping/disabling tests; mocks of the database in ITs; network calls in Surefire tests; printing env values; editing files of T04/T05.

## Handoff (final message)
Changed files; Red run output (reason); final `./mvnw verify` counts per plugin (run/failures/errors/skipped) + BUILD line + duration; startup lines; how V2 receives the data dir; any deviation or contradiction.

## Parallel-run rules (added by the orchestrator before dispatch)
- Two other workers build the same module at the same time. **Every** Maven command you run must use your own build folder: `./mvnw -pl backend -Dbuild.dir=target-t03 ...` (for example `./mvnw -pl backend -Dbuild.dir=target-t03 verify`). Never build into `target/`; it belongs to the orchestrator's evidence run.
- Do **not** start the application (no `spring-boot:run`, no `java -jar`): port 8080 is shared. Replace the startup step with "not run — orchestrator runs it" in your Handoff. Startup and the evidence `verify` are done by the orchestrator on the combined tree (plan decision A-17).
- Your `verify` with `-Dbuild.dir` is Red/Green feedback only (plan decision A-06), but it must be green before you hand back.
- Do not delete files (deletion is blocked in this environment). If a file should go away, list it in the Handoff.
