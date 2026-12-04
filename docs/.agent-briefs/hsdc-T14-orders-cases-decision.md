# Brief hsdc-T14 — Order lookup, case storage, final decision, case view

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T14 |
| Worker | Claude Code subagent, Sonnet 5.5 |
| Runs in parallel with | wave C workers T06 (`rules/**`), T07 (`decision/**`), T08 (`imaging/**`), T09 (`llm/guard/**`), T10 (`cases/validation/**`), T11 (`llm/prompt/**`, resources `policies/`, `prompts/`). Touch only your files. |
| Shell | Bash (Git Bash). Maven: `./mvnw` inside `app/`. Repository root `d:\projects\jsystems-claude-code-2026-12`; absolute paths. |

## Goal and observable outcome
On the real SQLite database built by the migrations:
- `GET /api/orders/{n}` returns the order, its items, the customer country and the customer's history (5 newest + remaining count), or the exact Polish 400/404 texts;
- the case repositories persist a case, its reduced image, stage runs, stage outputs and chat messages, and `CaseView` restores all of it (AC-37, AC-42);
- `GET /api/cases/{id}` and `GET /api/cases/{id}/image` serve it;
- `POST /api/cases/{id}/decision` stores CONFIRM/MANUAL decisions with the state rules, the guarded update and `differsFromProposal`.

The case pipeline, submission and retry are **not** yours (T15); T15 will call your `CaseRepository`, `StageRunRepository` and `CaseImageRepository`.

## Specification (source of truth)
- `docs/ADR/001-backend-api.md`: §3.2 (layers), §3.3 (state machine, decision rules), §4 (`OrderLookupResponse`, `CaseView`, `DecisionRequest`, enums), §5 `GET /api/orders/{orderNumber}`, `GET /api/cases/{id}`, `GET /api/cases/{id}/image`, `POST /api/cases/{id}/decision`, "Order lookup sequence", §8 rows "Order lookup" and "Decision rules", TAC-001-07.
- `docs/ADR/004-*.md`: §3.3 conventions (ISO dates, UTC millisecond timestamps, codes, whole-document JSON columns), §4 tables `cases`, `case_images`, `stage_runs`, `case_messages`, §5 repository operations, §8 rows "Case round trip" and "History query", TAC-004-02, TAC-004-04.
- `docs/PRD.md` AC-04…AC-08, AC-37…AC-42.

## Existing code (committed — read, do not edit)
- `pl.course.copilot.common` (T04, frozen): `CaseType`, `ReasonCategory`, `EquipmentCategory`, `Decision`, `NextStep`, `DecisionSource`, `Stage`, `StageStatus`, `CaseStatus`, `OrderVerification`, `HistorySource`, `RuleResult`, `Judgment`, `AppliedThresholds`, `Proposal`, `ImageDescription`, `ApiException` (+ `ErrorCode`), `ApiExceptionHandler` (maps `ApiException` to problem+json with `code` and `fieldErrors`; `MethodArgumentTypeMismatchException` → 400 generic). Missing something → stop and report; do not add it to `common`.
- `pl.course.copilot.persistence` (T03): writer `JdbcClient` (primary) and `@AppRead JdbcClient` (read-only pool). Reads use `@AppRead`; writes use the writer. `PersistenceITConfig` (test) is a narrow context with only persistence + Flyway — reuse it for repository ITs.
- `pl.course.copilot.sampledata.SampleDataRepository` (T03): `findOrder`, `findCustomerHistory`, `findProductByName`, `listProducts`, records `OrderView`, `OrderItemView`, `HistoryEntry`, `Product`. **Note from T03:** `findCustomerHistory` returns raw stored codes — historical rows use lower case (`complaint`, `accepted`), app cases upper case (`RETURN`, `ACCEPTED`); app-case decision is `COALESCE(final_decision, proposed_decision)`; app-case date is the first 10 characters of `created_at`. Map both to the API codes in your service. You may edit `SampleDataRepository` only if a query is missing or wrong; say so in the Handoff.
- Schema: `src/main/resources/db/migration/V4__Application_tables.sql` (T03). Do not change migrations; if a column is missing, stop and report.
- `pl.course.copilot.config.AppProperties` (`businessDate()`, `limits()`).

## Design (fixed)
- `sampledata/OrderLookupService` + `sampledata/OrderController`: path variable as `String`; not a positive integer → `ApiException` 400 "Numer zamówienia musi być liczbą"; not found → 404 "Nie znaleziono zamówienia o numerze {n}". Response per ADR-001 §4 (`equipmentCategory` as the `EquipmentCategory` code from the sample category value; history `type`/`decision` as API codes; `source` `HISTORICAL`/`APP_CASE`; no customer name).
- `cases/persistence/`: `CaseRepository` (insert(case, image) in one writer transaction; saveStageOutput; setStatus; saveFinalDecision with the guard `status IN ('AWAITING_DECISION','FAILED')` in the WHERE clause, 0 rows → 409; findView), `StageRunRepository` (start → attempt number; finish; latestAttempts), `ChatMessageRepository` (append with `seq = max + 1` inside the writer transaction; updateStatus; list), `CaseImageRepository` (find). JSON columns are written and read as whole documents with the Spring-managed Jackson mapper.
- `cases/view/`: `CaseView` record(s) exactly per ADR-001 §4, `CaseViewAssembler`, `CaseQueryController` (`GET /api/cases/{id}` → 404 "Nie znaleziono sprawy"; `GET /api/cases/{id}/image` → `image/jpeg` with `Cache-Control: private, max-age=3600`, 404 when none).
- `cases/decision/`: `DecisionRequest`, `FinalDecisionService`, `CaseDecisionController` (`POST /api/cases/{id}/decision` → `200 CaseView`). Rules per ADR-001 §3.3 and §5: CONFIRM only in `AWAITING_DECISION` with next step `READY` (else 409); MANUAL needs a decision and a justification (missing → 400 "Podaj uzasadnienie decyzji"; > 2000 characters → 400); `CLOSED` → 409 "Decyzja została już zapisana"; `PROCESSING` → 409; `differsFromProposal` = decision ≠ `proposed_decision`, null when there is no proposed decision. The status becomes `CLOSED`.
- Timestamps from an injectable `java.time.Clock` bean (define one in your package if none exists; never call `Instant.now()` directly in repositories), formatted ISO-8601 UTC with milliseconds.
- Validation errors are raised as `ApiException` (the handler does not map Bean Validation exceptions).

## Steps (failing tests first; real temp SQLite, no fakes of the database)
1. Red first:
   - `OrderLookupIT`: orders with 1, 2 and 3 items (find real order numbers with a query in the test setup, not hard-coded guesses), unknown number → exact 404 text, `abc` and `0` → 400 text, a cancelled and a pending order are returned with their status, response time ≤ 2 s measured (TAC-001-07). Through HTTP (`@SpringBootTest(webEnvironment = RANDOM_PORT)` with `app.db.path` pointing to a temp file).
   - `HistoryQueryIT`: a customer with more than 5 entries → newest 5 + remaining count; app cases included after inserting one through `CaseRepository`; a customer with no history → empty list.
   - `CaseRoundTripIT` (ADR-004 §8): insert case + image, save every stage output, start/finish stage runs, append messages, final decision → `findView` returns everything; second decision → 409.
   - `FinalDecisionIT`: CONFIRM on `NEEDS_REVIEW` → 409; MANUAL without justification → 400 exact text; MANUAL equal to the proposal → `differsFromProposal=false`; different → `true`; no proposed decision → null; decision on `CLOSED` → 409 exact text; on `PROCESSING` → 409.
   - `NoSampleTableWritesTest` (TAC-004-02): scan the main source tree's SQL strings for `INSERT|UPDATE|DELETE` on `customers|products|orders|order_items|complaints`.
2. Record the Red failure. Implement. Green.
3. `./mvnw -pl backend -Dbuild.dir=target-t14 verify` from `app/` green; record counts.

## Editable files
`app/backend/src/main/java/pl/course/copilot/sampledata/OrderLookupService*.java`, `.../sampledata/OrderController*.java`, `.../sampledata/OrderLookupResponse*.java`, `.../cases/persistence/**`, `.../cases/view/**`, `.../cases/decision/**`, and the matching test folders `app/backend/src/test/java/pl/course/copilot/{sampledata,cases/persistence,cases/view,cases/decision}/**` (new test files only in `sampledata/`). `SampleDataRepository.java` only as described above.

## Forbidden
Git writes; editing `common/**`, `persistence/**`, migrations, `application.yml`, `pom.xml`; mocking the database or any LLM/Jev; skipped tests; reading `.env`; starting the app (the orchestrator does startup and curl evidence).

## Parallel-run rules
Always `-Dbuild.dir=target-t14`; never start the app; never delete files; no git writes; no skipped tests. Your `verify` also runs the committed real-endpoint ITs (the key is in the environment).

## Handoff
Changed files; Red output; final Surefire/Failsafe counts + BUILD line; the JSON of one `OrderLookupResponse` (from a test log) and one `CaseView`; every place the ADRs were ambiguous and how you read it; any change to `SampleDataRepository` and why; contradictions.
