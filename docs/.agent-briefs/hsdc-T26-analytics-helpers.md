# Brief hsdc-T26 — Analytics periods, ambiguity, show-SQL intent, correction policy, error translator

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T26 |
| Worker | Claude Code subagent, Haiku 5.5 |
| Runs in parallel with | T22b (`**/eval/**`, build dir `target-t22b`) and T25 (`analytics/guard/**`, build dir `target-t25`). Touch only your files. |
| Shell | Bash (Git Bash). Maven `./mvnw` inside `app/`. Repository root `d:\projects\jsystems-claude-code-2026-12`; absolute paths. |

## Goal
Five small pure classes from ADR-006, each with a unit test written first. No Spring context, no model calls, no database.

## Specification (source of truth)
`docs/ADR/006-analytics-chat.md`: the component table in **§3** (`ShowSqlIntent`, `PeriodAmbiguityDetector`, `PeriodCatalogue`, `CorrectionPolicy`, `SqlErrorTranslator`), **§3.1** (ambiguity rules, quick replies, catalogue definitions), **§3.4** steps 4–5 (correction loop, the final message), **D-006-2**, **§8** rows "Ambiguity", "Period catalogue", "Correction policy". `docs/PRD.md` AC-53, AC-57. `AppProperties.Analytics.maxCorrections` (in `app/backend/src/main/java/pl/course/copilot/config/AppProperties.java`) is the configured number of corrections; read how it is set in `application.yml`; do not edit either.

## Classes (package `pl.course.copilot.analytics.<sub>`)
1. `period/PeriodCatalogue` — `forBusinessDate(LocalDate d)` → the four named ranges of §3.1 (*ostatnie 30 dni* = [D−30, D−1], *ostatni kwartał* = last complete calendar quarter before D, *ostatnie 12 miesięcy* = [D−12 months, D−1], *bieżący rok* = [1 Jan, D−1]) with Polish labels, plus a method rendering them as literal lines for a prompt (e.g. `ostatni kwartał: 2026-04-01 … 2026-06-30`). Tests: D = 2026-07-01 (Q2 2026; last 30 days 2026-06-01…2026-06-30), D = 2026-01-15 (Q4 2025), D = 2026-03-31, D = 2026-04-01, a leap-year case (D = 2028-03-01 → last 30 days start 2028-01-31).
2. `period/PeriodAmbiguityDetector` — `isAmbiguous(String message, LocalDate businessDate)` per §3.1, case-insensitive, diacritics normalised; the term lists in `src/main/resources/knowledge/analytics-period-terms.txt` (your format, commented, loaded from the classpath). Explicit-period detection: ISO date, Polish month names in any grammatical case you list (e.g. *marzec/marca/marcu*), a 4-digit year, *ostatnie N dni/tygodni/miesięcy* (also *ostatnich*), *kwartał* with a number (I–IV or 1–4) or with *ostatni/poprzedni*. Plus `quickReplies()` → the three labels of §3.1. Tests: every §8 row, *w tym roku* on 2026-12-15 and 2026-01-31 (ambiguous) vs 2026-07-01 and 2026-02-01 (not), *ostatnio w marcu 2026* (not), *NIEDAWNO* and *niedawno* (ambiguous), a message with no period at all (not ambiguous).
3. `intent/ShowSqlIntent` — `matches(String message)`: deterministic detection of requests such as *pokaż SQL*, *jakie zapytanie*, *pokaż zapytanie*, *jaki SQL*; diacritics-insensitive (*pokaz sql*). Plus the constant reply `W tej rozmowie nie wykonano jeszcze zapytania.` Tests include negatives (*Ile zapytań klientów było w marcu?* must not match — choose the patterns so it does not).
4. `policy/CorrectionPolicy` — per user turn: at most `1 + maxCorrections` executions; record SUCCESS / FAILED / REJECTED (a guard rejection counts as a failed execution, §3.2); report whether the loop may continue and whether it is exhausted; the final message `Nie udało się odpowiedzieć na pytanie. Ostatni błąd: {error}` built from the last plain-language error. Tests: success first ends the loop; F,F,F → exhausted after the 3rd with the last error in the message; F,S → ends with success; maxCorrections from the constructor (test 2 and another value).
5. `errors/SqlErrorTranslator` — SQLite error text (e.g. `[SQLITE_ERROR] SQL error or missing database (no such column: foo)`) → Polish: no such column → `Zapytanie odwołuje się do nieistniejącej kolumny {x}`; no such table → `Zapytanie odwołuje się do nieistniejącej tabeli {x}`; syntax error (`near "...": syntax error`) → `Błąd składni zapytania`; interrupted → `Zapytanie przekroczyło limit czasu`; anything else → a generic Polish message without the raw driver text. Get the exact message formats from a **real** sqlite-jdbc run, not from memory: write a tiny throwaway JUnit test or `jshell` against an in-memory `jdbc:sqlite::memory:` with the project's `org.xerial:sqlite-jdbc` (version from `app/backend/pom.xml`/the dependency tree) that triggers each error and prints `getMessage()`, then copy those strings into your test inputs and say so in a comment (date, driver version). For "interrupted", use `Statement.cancel()` on a long recursive CTE. Do not keep the throwaway file; leave it out of the source tree.

## Steps
1. Red: write the five test classes first; run them and record assertion failures (use stubs that compile).
2. Implement. Green.
3. `./mvnw -B -pl backend test -Dbuild.dir=target-t26` from `app/`; record counts (0 skipped).

## Editable files
`app/backend/src/main/java/pl/course/copilot/analytics/{period,intent,policy,errors}/**`, the matching test folders, and the new `app/backend/src/main/resources/knowledge/analytics-period-terms.txt`. Nothing else.

## Forbidden
Git writes; editing other files; new dependencies; Spring contexts in these tests; skipped tests; reading `.env`; deleting files (put any throwaway file in the scratchpad, `C:\Users\labuser\AppData\Local\Temp\claude\s\647876592748\scratchpad\t26\`); `cd` into `node_modules`.

## Handoff
Changed files; Red output; final Surefire counts and the BUILD line; the real sqlite-jdbc messages you captured (driver version); any ADR ambiguity and how you resolved it.
