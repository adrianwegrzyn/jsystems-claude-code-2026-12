# ADR-006: Analytics Chat (Phase 2)

**Date:** 2026-12-03
**Status:** Accepted
**Relates to:** [`000-main-architecture.md`](000-main-architecture.md)

---

## 1. Scope

Phase 2 is the manager's Polish analytics chat (PRD 4.10, AC-51…AC-58). This ADR covers:
- the session and message model;
- the ambiguity detector;
- the analytics agent and its tool;
- the SELECT guard;
- the read-only executor with the row limit and the timeout;
- the correction loop;
- the "pokaż SQL" behaviour;
- the audit log;
- the API.

The UI is in [005](005-frontend.md). The tables and the data source are in [004](004-persistence.md). The LLM client is in [002](002-llm-integration.md).

---

## 2. Technology Documentation References

| Library | Context7 ID or official docs | Used for |
|---|---|---|
| openai-java 4.117.0 (Chat Completions, tools, streaming) | https://github.com/openai/openai-java | Analytics agent |
| sqlite-jdbc `Statement.cancel()` → `sqlite3_interrupt` | https://github.com/xerial/sqlite-jdbc/blob/master/USAGE.md · https://sqlite.org/c3ref/interrupt.html | Enforcing the 5 s timeout |
| SQLite `query_only`, SELECT syntax, `WITH` | https://sqlite.org/pragma.html#pragma_query_only · https://sqlite.org/lang_select.html · https://sqlite.org/lang_with.html | Guard rules, read-only enforcement |

Context7 IDs: see [000 Section 2](000-main-architecture.md#2-technology-documentation-references) (resolved 2026-12-04).

Important finding from the research: in sqlite-jdbc, `Statement.setQueryTimeout` only sets the busy timeout. **It does not stop a long-running SELECT.** The timeout must be enforced by calling `Statement.cancel()` from a scheduled task.

---

## 3. Component Design

| Component | Responsibility |
|---|---|
| `AnalyticsController` | Session and message endpoints; returns 404 when `app.features.phase2=false` |
| `AnalyticsConversationService` | Orchestrates one user turn: the show-SQL intent, the ambiguity check, the agent loop, persistence and the SSE events |
| `ShowSqlIntent` | A deterministic detector for requests such as "pokaż SQL", "jakie zapytanie", "pokaż zapytanie". It answers with the last executed SQL of the session, taken verbatim from `sql_audit_log`, without a model call (AC-52). If no SQL has been executed yet, it replies "W tej rozmowie nie wykonano jeszcze zapytania." |
| `PeriodAmbiguityDetector` | Deterministic, see 3.1 |
| `PeriodCatalogue` | Computes standard periods from the business date and passes them to the prompt as literal date ranges, so the model never does date arithmetic itself |
| `AnalyticsAgent` | Chat Completions (`ANALYTICS_MODEL`) with the system prompt `prompts/analytics.md`, the schema description, the period catalogue, the business date and the row limit. It has one tool, `run_sql(sql: string, ≤ 5000 characters)`. Its replies stream as `delta` events |
| `SelectGuard` | Deterministic validation, see 3.2 |
| `ReadOnlyQueryExecutor` | Runs the SQL on the analytics data source with a row limit and a timeout, see 3.3 |
| `CorrectionPolicy` | Counts failed executions per user turn: at most 3 executions in total (1 + 2 corrections) (AC-57) |
| `SqlErrorTranslator` | Maps SQLite errors to plain Polish, for example: no such column → "Zapytanie odwołuje się do nieistniejącej kolumny {x}"; no such table → "…do nieistniejącej tabeli {x}"; syntax error → "Błąd składni zapytania"; interrupted → "Zapytanie przekroczyło limit czasu" |
| `SqlAuditLog` | Appends one row per executed or rejected statement (AC-56) |

### 3.1 Ambiguous periods (AC-53)
- A user message is **ambiguous** when either:
  - it contains a vague period term: "ostatnio", "niedawno", "ostatnimi czasy", "w ostatnim czasie", "jakiś czas temu"; or
  - it contains "w tym roku" or "w zeszłym roku" while the business date is between December 1 and January 31.

  It is **not** ambiguous when it also contains an explicit period: an ISO date, a month name with or without a year, a 4-digit year, "ostatnie N dni/tygodni/miesięcy", or "kwartał" with a number or with "ostatni"/"poprzedni".
- The match is case-insensitive and normalises diacritics. The term lists are stored in `resources/knowledge/analytics-period-terms.txt`.
- When the message is ambiguous, no model call and no query are made. The reply is a clarification message: "Jaki okres mam przyjąć?". It comes with quick replies built from the `PeriodCatalogue`: "ostatnie 30 dni", "ostatni kwartał", "ostatnie 12 miesięcy".
- When the user answers, the next turn sends the agent the original question together with the clarification.

**PeriodCatalogue definitions,** relative to the business date D:
- ostatnie 30 dni = [D − 30, D − 1]
- ostatni kwartał = the last *complete* calendar quarter before D. For D = 2026-07-01 this is 2026-04-01 … 2026-06-30.
- ostatnie 12 miesięcy = [D − 12 months, D − 1]
- bieżący rok = [Jan 1 of D's year, D − 1]

The prompt gives these as explicit date ranges, and the agent must use them.

### 3.2 SELECT guard (AC-54)
A statement is accepted only when all of these hold:
1. Its length is 1–5000 characters.
2. After removing `--` line comments and `/* */` block comments outside quoted literals, the tokens (with string literals and quoted identifiers kept intact) contain no `;`, except an optional single trailing `;` followed only by whitespace.
3. The first keyword is `SELECT`, or `WITH` whose main statement after the CTE list is a `SELECT`. SQLite allows `WITH … INSERT/UPDATE/DELETE`, and those are rejected.
4. None of these keywords appears anywhere outside literals: INSERT, UPDATE, DELETE, REPLACE, UPSERT, DROP, ALTER, CREATE, ATTACH, DETACH, PRAGMA, VACUUM, REINDEX, ANALYZE, BEGIN, COMMIT, ROLLBACK, SAVEPOINT, RELEASE.
5. None of these functions is called: `load_extension`, `readfile`, `writefile`, `edit`, `fts3_tokenizer`.
6. No denied identifier is referenced (case-insensitive, quoted or not): the application tables listed in 3.5 other than `v_cases`, and `sqlite_master`/`sqlite_schema`.

A rejection records `REJECTED` in the audit log with the reason, and returns the reason to the agent as a tool error. **It counts as a failed execution.** The read-only, query-only data source (004) stays in place as a second barrier, independent of the guard.

### 3.3 Read-only execution (AC-51, AC-55)
- The statement runs on the analytics data source with `setMaxRows(rowLimit + 1)`, the default row limit being 200.
- A scheduled task calls `Statement.cancel()` after 5 s, which SQLite reports as an interrupt. The outcome is then `TIMEOUT`, and the user sees "Zapytanie przekroczyło limit czasu".
- When `rowLimit + 1` rows are read, only `rowLimit` rows are kept and `truncated = true`.
- The result has the column names, the rows (values rendered as strings, NULL as empty) and the row count. The UI table always comes from this executor result, never from text the model writes.
- The model receives the columns and the rows, capped at 20,000 characters, together with the truncation flag. It must state the truncation in its summary. Code also appends "Wynik obcięty do {limit} wierszy" to the table caption, so the requirement holds even if the model omits it.

### 3.4 Agent loop per user turn
1. If the message is a show-SQL request, answer it and stop.
2. If the message is ambiguous, send the clarification and stop.
3. Call the agent with streaming and the `run_sql` tool, with the context: the system prompt, the schema description and the session's earlier messages (summaries plus the SQL of earlier answers).
4. When the agent calls `run_sql`, pass the statement through the guard, then the executor, then the audit log.
   - On success, return the result to the agent, then call the agent again **without tools** to write the summary. Only one successful query is allowed per turn.
   - On failure, return the Polish error to the agent with the tools still enabled, and increase the failure count.
5. After the 3rd failed execution, stop the loop. Reply "Nie udało się odpowiedzieć na pytanie. Ostatni błąd: {plain-language error}" (AC-57).
6. When the agent answers without calling the tool (out-of-data questions, PRD 11.7), stream its text. The prompt requires it to name the missing data, such as profit margins, and never to invent numbers.
7. **Number check:** every number in the summary must appear in the result table, or be derivable as the row count. A mismatch appends the note "Uwaga: podsumowanie zawiera liczby spoza wyniku zapytania." It never silently corrects the text.

### 3.5 Schema description given to the agent
The schema description is generated from `PRAGMA table_info` at startup. It is generated on the writer connection, because PRAGMA is blocked for the analytics connection. It contains:
- the tables `products`, `customers`, `orders`, `order_items`, `complaints` and the view `v_cases`;
- one English sentence per column, plus value domains. For example, `complaints.type` is `complaint` or `return`; the reason categories are given in English together with their Polish labels; the decisions are `accepted`, `rejected`, `partial refund`;
- the rule that dates are ISO text, so date ranges compare as strings.

The application tables other than `v_cases` are neither described nor allowed: `cases`, `case_messages`, `case_images`, `stage_runs`, `analytics_sessions`, `analytics_messages` and `sql_audit_log` are on a denied-identifier list in the guard (rule 6 in 3.2). Application data is therefore readable only through `v_cases`, which excludes customer free text and chat content.

---

## 4. Data Structures

- **AnalyticsTurnRequest:** `content` (1–2000 characters).
- **QueryResult:** columns [string], rows [[string]], rowCount, truncated, durationMs.
- **AnalyticsMessageView:**
  - id, role, kind (`USER` / `ANSWER` / `CLARIFICATION` / `ERROR`);
  - content (Markdown);
  - table (QueryResult or null);
  - sql (string or null; the executed SQL, shown behind *Pokaż SQL*);
  - quickReplies [string];
  - createdAt.
- **AuditEntry:** as defined in 004.
- **SSE events:**
  - `delta` {text};
  - `table` {columns, rows, rowCount, truncated};
  - `clarification` {question, quickReplies};
  - `message` {messageId, sql?};
  - `error` {code, message}.

---

## 5. Interface Contracts

### `POST /api/analytics/sessions`
→ `201` {sessionId (UUID)}. Used by *Nowa rozmowa* and on the first visit.

### `POST /api/analytics/sessions/{id}/messages` (JSON → text/event-stream)
- Input: `content`. Over 2000 characters → `400` "Wiadomość może mieć maksymalnie 2000 znaków".
- Unknown session → `404`. A turn already in progress in the session → `409`.
- Output: the SSE events from Section 4. The stream always ends with `message` or `error`.

### `GET /api/analytics/sessions/{id}`
→ `200` {sessionId, messages [AnalyticsMessageView]}.

All analytics endpoints return `404` when Phase 2 is disabled.

---

## 6. Technical Decisions

### D-006-1 A deterministic guard plus a database-level read-only connection
**Status:** Accepted
**Date:** 2026-12-03
**Context:**
- AC-54 requires every non-SELECT statement to be rejected before execution, "regardless of the prompt".
- LLM-generated SQL cannot be trusted.
**Decision:** A hand-written token-level guard runs before execution. On top of it, the analytics connection is opened read-only with `query_only`.
**Rejected alternatives:**
- An SQL parser library (JSqlParser): its SQLite dialect coverage was not verified, and parse failures would reject valid SQLite.
- Relying on the read-only connection alone: AC-54 requires rejection before execution, and it must be audited as a rejection.
**Consequences:**
- (+) Two independent barriers, each testable.
- (-) The guard can reject exotic but valid SELECTs, for example a column named `update` used without quotes. This is acceptable, and the agent can correct the query.
**Review trigger:** If more than 10% of legitimate evaluation questions are rejected by the guard.

### D-006-2 The date arithmetic for periods is done by code
**Status:** Accepted
**Date:** 2026-12-03
**Context:** Questions use relative periods ("ostatni kwartał"). The business date is fixed, not today.
**Decision:** `PeriodCatalogue` computes explicit date ranges from the business date and injects them into the prompt. The ambiguity detector is deterministic.
**Rejected alternatives:**
- Letting the model compute the dates: error-prone, and it contradicts the spirit of AC-18.
**Consequences:**
- (+) Correct periods, and AC-53 is testable without a model.
- (-) The term lists need maintenance.
**Review trigger:** If managers often use period phrasings that are missing from the lists.

### D-006-3 The UI table comes from the executor, the SQL from the audit log
**Status:** Accepted
**Date:** 2026-12-03
**Context:** AC-51 and AC-52 require a correct table and the *exact* SQL.
**Decision:** The model writes only the summary. The table rows and the SQL shown come from the executor result and the audit row.
**Rejected alternatives:**
- A table written by the model in Markdown: it can hallucinate rows.
**Consequences:**
- (+) Exact data.
- (-) The summary can still misstate numbers. This is mitigated by the number check in 3.4.
**Review trigger:** None foreseen.

---

## 7. Diagrams

### Component diagram
```mermaid
classDiagram
  class AnalyticsController
  class AnalyticsConversationService
  class ShowSqlIntent
  class PeriodAmbiguityDetector
  class PeriodCatalogue
  class AnalyticsAgent
  class SelectGuard
  class ReadOnlyQueryExecutor
  class CorrectionPolicy
  class SqlAuditLog
  AnalyticsController --> AnalyticsConversationService
  AnalyticsConversationService --> ShowSqlIntent
  AnalyticsConversationService --> PeriodAmbiguityDetector
  AnalyticsConversationService --> AnalyticsAgent
  AnalyticsConversationService --> CorrectionPolicy
  AnalyticsAgent --> PeriodCatalogue
  AnalyticsConversationService --> SelectGuard
  AnalyticsConversationService --> ReadOnlyQueryExecutor
  AnalyticsConversationService --> SqlAuditLog
```

### Happy path (flow 4.10)
```mermaid
sequenceDiagram
  autonumber
  actor M as Manager
  participant UI as Angular
  participant S as AnalyticsConversationService
  participant AG as Analytics agent (Chat Completions)
  participant G as SelectGuard
  participant X as ReadOnlyQueryExecutor
  participant A as SqlAuditLog
  M->>UI: "Ile zwrotów Nexon X15 w ostatnim kwartale i ile uznano?"
  UI->>S: POST /messages
  S->>S: Show-SQL intent? no. Ambiguous? no ("ostatnim kwartale" is explicit)
  S->>AG: question + schema + periods (Q2 2026 = 2026-04-01..2026-06-30), tool run_sql
  AG-->>S: tool_call run_sql(SELECT ...)
  S->>G: validate
  G-->>S: ok
  S->>X: execute (max 201 rows, cancel at 5 s)
  X-->>S: QueryResult
  S->>A: EXECUTED, row count
  S-->>UI: table event
  S->>AG: tool result, no tools
  AG-->>S: summary deltas
  S-->>UI: delta events, message {sql}
```

### Clarification (AC-53)
```mermaid
sequenceDiagram
  actor M as Manager
  participant UI as Angular
  participant S as AnalyticsConversationService
  M->>UI: "Ile reklamacji było ostatnio?"
  UI->>S: POST /messages
  S->>S: PeriodAmbiguityDetector → ambiguous
  S-->>UI: clarification {question, quickReplies}
  Note over S: No model call, no query, nothing in the audit log
  M->>UI: click "ostatnie 30 dni"
  UI->>S: POST /messages "ostatnie 30 dni"
  S->>S: Combine with the original question → agent loop
```

### Correction loop and rejection (AC-54, AC-57)
```mermaid
sequenceDiagram
  participant S as Service
  participant AG as Agent
  participant G as SelectGuard
  participant X as Executor
  participant A as Audit
  AG-->>S: run_sql(SQL 1)
  S->>G: validate
  G-->>S: ok
  S->>X: execute
  X-->>S: error no such column
  S->>A: ERROR attempt 1
  S->>AG: Polish error, tools on
  AG-->>S: run_sql(SQL 2 with DELETE)
  S->>G: validate
  G-->>S: rejected (DELETE)
  S->>A: REJECTED attempt 2
  S->>AG: rejection reason, tools on
  AG-->>S: run_sql(SQL 3)
  S->>X: execute
  X-->>S: timeout (cancel at 5 s)
  S->>A: TIMEOUT attempt 3
  S-->>S: 3 failures → stop
  S-->>S: Reply "Nie udało się odpowiedzieć… Ostatni błąd: Zapytanie przekroczyło limit czasu"
```

---

## 8. Testing Strategy

### Test scenarios for this area

| Scenario | Type | Input | Expected output | Edge cases |
|---|---|---|---|---|
| Guard accepts | Unit | Plain SELECT; WITH…SELECT; trailing `;`; keywords inside string literals (`WHERE reason_category = 'update'`) | Accepted | Quoted identifier `"delete"` → accepted |
| Guard rejects | Unit | INSERT, UPDATE, DELETE, DROP, ATTACH, PRAGMA, `SELECT 1; DROP TABLE x`, `WITH x AS (…) DELETE …`, a comment hiding `;` + DROP, `load_extension(…)`, `SELECT * FROM cases` | Rejected with a reason | 5001-character statement |
| Ambiguity | Unit | "ostatnio", "niedawno", "w tym roku" with business date 2026-12-15 vs 2026-07-01, "ostatnio w marcu 2026" | Ambiguous, ambiguous, ambiguous / not, not | Diacritics stripped ("niedawno" vs "NIEDAWNO") |
| Period catalogue | Unit | Business date 2026-07-01 | Q2 2026 = 2026-04-01…2026-06-30; last 30 days = 2026-06-01…2026-06-30 | Business date 2026-01-15 → last quarter = Q4 2025 |
| Correction policy | Unit | A sequence of execution outcomes | Stops after the 3rd failure; success ends the loop | — |
| Read-only and timeout | Integration (SQLite) | A heavy recursive CTE on the analytics DS | Cancelled at 5 s ± 0.5 s; outcome TIMEOUT; Polish message | A write through this DS fails at the SQLite level |
| Row limit | Integration (SQLite) | `SELECT * FROM orders` | 200 rows, `truncated` = true, caption present | Exactly 200 rows → not truncated |
| Flow 4.10 | Integration (real endpoints) | "Ile zwrotów Nexon X15 w ostatnim kwartale i ile uznano?" | One EXECUTED audit row; table non-empty; Polish summary; numbers in the summary present in the table | — |
| Show SQL | Integration (real endpoints) | Then "pokaż SQL" | The reply contains exactly the audited SQL; no model call (verified by no new `stage`/model log line) | Before any query → "W tej rozmowie nie wykonano jeszcze zapytania." |
| Out-of-data question | Integration (real endpoints) | "Jaka jest marża na laptopach?" | No query executed; the reply names the missing data | — |

The correction loop under real model behaviour is observed in the evaluation and E2E logs. Its control logic is covered by the `CorrectionPolicy` unit test. No model output is simulated.

### Technical acceptance criteria

- TAC-006-01: No statement reaches `ReadOnlyQueryExecutor` without passing `SelectGuard`. Every guard rejection and every execution writes exactly one `sql_audit_log` row with the session id.
- TAC-006-02: A query running longer than 5 s is interrupted within 5.5 s, and no result is shown.
- TAC-006-03: The analytics agent cannot read `cases.form_json` or chat contents: the guard rejects those tables and `v_cases` excludes the free-text fields.
- TAC-006-04: An ambiguous question produces no audit row and no model call.
- TAC-006-05: The SQL shown on request is byte-identical to the `sql_text` of the latest EXECUTED audit row in the session.
