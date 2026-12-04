# Brief hsdc-T25 — Analytics SELECT guard

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T25 |
| Worker | Claude Code subagent, Sonnet 5.5 (security-relevant) |
| Runs in parallel with | T22b (EvalIT, `app/backend/src/test/java/**/eval/**`, build dir `target-t22b`) and T26 (`analytics/{period,intent,policy,errors}/**`, build dir `target-t26`). Touch only your files. |
| Shell | Bash (Git Bash). Maven `./mvnw` inside `app/`. Repository root `d:\projects\jsystems-claude-code-2026-12`; absolute paths. |

## Goal and observable outcome
A pure, deterministic `SelectGuard` in `pl.course.copilot.analytics.guard` that accepts or rejects one SQL statement exactly as ADR-006 §3.2 says, returning either "accepted" or a rejection with a Polish reason the agent can act on (it becomes a tool error and an audit row in T27/T28, which are not yours).

## Specification (source of truth)
`docs/ADR/006-analytics-chat.md` **§3.2** (the six rules), **§3.5** (the denied identifiers: `cases`, `case_messages`, `case_images`, `stage_runs`, `analytics_sessions`, `analytics_messages`, `sql_audit_log`, plus `sqlite_master`/`sqlite_schema`; `v_cases` is allowed), **D-006-1** (hand-written token-level guard, no SQL parser library), **§8** rows "Guard accepts" / "Guard rejects", TAC-006-03. `docs/PRD.md` AC-54. Check the real application table names in `app/backend/src/main/resources/db/migration/V4__Application_tables.sql` and report any difference from the §3.5 list (do not edit the migration).

## Design (fixed)
- Input: the raw statement string. Output: a small result type (accepted / rejected + reason). No Spring dependency needed; if you make it a `@Component`, keep the logic in plain methods testable without a context.
- A tokenizer that understands SQLite lexical rules well enough for the rules: `'…'` string literals with `''` escapes, `"…"`, `` `…` `` and `[…]` quoted identifiers, `--` line comments, `/* */` block comments (an unterminated block comment or literal → reject), `;`, words, numbers, punctuation. Keywords and identifiers are compared case-insensitively; a denied table name is denied also when quoted (`"cases"`, `[cases]`), while a keyword inside a quoted identifier is not a keyword (`"delete"` is accepted per §8).
- Rule 3: for `WITH`, skip the CTE list (balanced parentheses, `RECURSIVE`, column lists) and require the main statement to start with `SELECT`.
- Rule 5: a forbidden function is a word followed by `(`, case-insensitive.
- Reasons in Polish, short and specific (for example "Dozwolone jest tylko jedno zapytanie SELECT", "Niedozwolone słowo kluczowe: DROP", "Niedozwolona tabela: cases", "Zapytanie przekracza 5000 znaków"). Name the offending token where it helps the agent correct the query.

## Steps (failing tests first)
1. Red: `SelectGuardTest` (JUnit, Surefire). Cover every §8 accept and reject row and edge case, plus: a `;` hidden after a `--` comment on the same line followed by DROP on the next line; `/* ; */` inside a comment (accepted when nothing else is wrong); `'a;b'` literal (accepted); a trailing `;` with trailing spaces/newlines (accepted); two statements; `WITH RECURSIVE … SELECT` (accepted); `WITH x AS (SELECT 1) DELETE FROM orders` (rejected); `with … update` lowercase; `SELECT * FROM "cases"`; `SELECT * FROM sqlite_schema`; `SELECT load_extension('x')`; `SELECT readfile('x')`; `SELECT * FROM v_cases` (accepted); empty and whitespace-only (rejected); exactly 5000 (accepted, if otherwise valid) and 5001 characters (rejected); a column alias named `update_count` (accepted: only whole tokens count); `REPLACE(` used as a string function — decide per §3.2 rule 4 (it is in the keyword list, so it is rejected) and state it in a test name. Record the Red output (compilation failure is not enough: get to assertion failures with a stub that accepts everything).
2. Implement the minimum. Green.
3. Mutation check: flip one rule (for example skip rule 6 for quoted identifiers), show the specific test that fails, revert.
4. Run `./mvnw -B -pl backend test -Dbuild.dir=target-t25` from `app/` and record the counts (0 skipped). The orchestrator runs the full `verify` later.

## Editable files
`app/backend/src/main/java/pl/course/copilot/analytics/guard/**` and `app/backend/src/test/java/pl/course/copilot/analytics/guard/**` (both new). Nothing else.

## Forbidden
Git writes; editing other files; SQL parser libraries or any new dependency; skipped tests; reading `.env`; deleting files; `cd` into `node_modules`.

## Handoff
Changed files; Red output; mutation-check evidence; final Surefire counts and the BUILD line; any table-name difference between ADR-006 §3.5 and V4; any SQL you chose to reject or accept where §3.2 was ambiguous, with the reason.
