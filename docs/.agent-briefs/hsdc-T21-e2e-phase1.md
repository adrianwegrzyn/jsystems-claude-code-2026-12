# Brief hsdc-T21 — E2E harness and Phase 1 E2E

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T21 (and A-08, A-15, A-21) |
| Worker | Claude Code subagent, Sonnet 5.5 |
| Runs in parallel with | Possibly T25/T26 (backend unit tests only, folders `target-t25`/`target-t26`). Nothing else uses ports 4200/8080 while you run. |
| Shell | Bash (Git Bash). Repository root `d:\projects\jsystems-claude-code-2026-12`; absolute paths. |

## Goal and observable outcome
A new `app/e2e/` Playwright Test project that starts a **fresh real stack** (backend jar + `ng serve`, real OpenRouter and Jev, nothing mocked) and passes P01–P08 and P11 for the Phase 1 screens, plus an `app/e2e/pom.xml` so that `./mvnw verify` runs it (the orchestrator adds the `<module>e2e</module>` line to `app/pom.xml`).

## Specification (source of truth)
- `docs/ADR/008-testing-and-evaluation.md` **§3.4** (stack startup, uploads, assertion rule, the P01–P11 table, the P08 failure config as amended by A-08), §3.1 (module order, `exec-maven-plugin`, `npm.cmd`/`npx.cmd` profile), §3.6, §8 "Skips" row (Playwright `forbidOnly: true` + a custom reporter whose `onEnd` returns `failed` when any test was skipped), TAC-008-04.
- `docs/PRD.md` §4 flows 4.1–4.9, §9.1–§9.2, the AC numbers named in the P-rows. `docs/ADR/005-frontend.md` §3.6 (screen texts), TAC-005-02 (Polish UI), TAC-005-03 (incremental streaming).
- Plan risks: **A-08** (resolved design for P08: `playwright.failure.config.ts`, its `webServer` starts only the frontend, a P08 fixture owns both backend launches), **A-15** (the API key comes from the process environment or the backend's own `.env` loading; pass `process.env` through to `webServer`; never read or print `.env` or the key).
- Template for the Maven module: `app/frontend/pom.xml` (packaging `pom`, exec executions, the `windows` profile that only swaps executable names).
- Look up Playwright Test facts (webServer array, `env`, `reuseExistingServer`, `gracefulShutdown`, how it kills the server process tree on Windows, `forbidOnly`, custom reporter `onEnd`) with Context7 for the version you install, and confirm with `npx playwright --help` / `npx playwright test --help`.

## Facts already verified by the orchestrator (2026-12-04)
- Backend: `java -jar app/backend/target/backend-0.0.1-SNAPSHOT.jar` (the orchestrator puts the current verified jar there before you start; do **not** run the backend Maven build yourself). Config keys and their env names are in `app/backend/src/main/resources/application.yml`: `APP_DB_PATH` (default `./data/copilot.db`; use a fresh temp file per run), `APP_SAMPLE_DATA_DIR` (default `../../course-materials/exercise-data`, **relative to the working directory**: start the jar with `cwd` = `app/backend` or pass an absolute path), `APP_PHASE2_ENABLED` / `APP_PHASE3_ENABLED` (ADR-008 says enabled; for Phase 1 specs keep them as ADR-008 says and include whatever nav links they add in P11 only if those screens exist), `app.timeouts.jev` (15 s; relaxed binding `APP_TIMEOUTS_JEV=1ms` for P08), `APP_BUSINESS_DATE` (default 2026-07-01). Ready check: `GET http://localhost:8080/api/config` = 200. On Windows `ng serve` child processes can survive their parent; make sure your runs leave ports 4200 and 8080 free (check with `curl` after each run and report it). If a port stays busy, stop and report; do not kill processes.
- Frontend: `npx ng serve` in `app/frontend` (proxy `/api` → `:8080` in `proxy.conf.json`; SSE through the proxy works, checked in T18). Do not change frontend files.
- Real timings: a new case takes 20–60 s through image, Jev and agent stages; a chat reply 3–8 s with first token in 0.8–2.8 s. Set test timeouts accordingly (generous per-test timeout, explicit `expect` timeouts on stage waits), and run with `workers: 1` unless you show that parallel runs stay green.
- Selectors: prefer roles and Polish accessible names (snapshot the real pages; for example the composer textarea is `getByRole('textbox', { name: 'Wiadomość' })` and the case page also has an `Uzasadnienie` textarea). Statuses in the UI: *Oczekuje na decyzję* etc.
- Message statuses in the chat: STOPPED shows "Odpowiedź zatrzymana"; Stop is visible only while streaming; after Stop the chat reloads the case about 1 s later.

## Rules for assertions
Assert structure and facts that follow from rules and code (decision labels, rule rows R1–R7 and their results, stage names, the closing line, validation messages, statuses, the tool chip label, the number of judgments). **Never assert model wording, and never what a photo shows.** Uploads use the real files in `assets/example-images/` only, except P04's non-image text file created by the test and the >10 MB file (create it at test time in the test's output dir, not in the repository; it may be non-image bytes with a `.jpg` name if the size check comes first — check the backend/frontend order of checks and assert the message the user actually gets).

## Data
P01 needs a real completed Nexon X15 order dated 2025-10-01 or later. Find one with a **read-only** query on the sample data (open `app/backend/data/copilot.db` with `sqlite3`/Python in read-only URI mode `file:…?mode=ro`, or the CSVs in `course-materials/exercise-data/csv/` except `complaints.csv`), record the query and result as a comment in the spec. Never query the `complaints` table. P02 and P03 likewise use real order ids found with recorded queries (P02: a completed order dated exactly 15 days before 2026-07-01).

## Steps (failing tests first)
1. Scaffold `app/e2e/` (`package.json` with exact versions, lockfile from `npm install`, `tsconfig.json` if needed, `playwright.config.ts`, `playwright.failure.config.ts`, a skip-failing reporter, `tests/p01…p08,p11*.spec.ts`, `.gitignore` for `node_modules`, `test-results`, `playwright-report`). Install only Chromium.
2. Red: for each spec, show it fails for the expected reason before it is complete (for example a selector or an expected text that is not there yet), or demonstrate the assertion catches a controlled defect (for example temporarily expecting *Uznana* where *Odrzucona* is right), then revert. Record the output.
3. Green: `npx playwright test` then `npx playwright test -c playwright.failure.config.ts` from `app/e2e`, each with counts (passed/failed/skipped/flaky = 0 retries hidden: set `retries: 0`).
4. `app/e2e/pom.xml`: executions `npm ci` → `npx playwright install chromium` → `npx playwright test` → `npx playwright test -c playwright.failure.config.ts` in the phases ADR-008 §3.1 names. You cannot add the module line; run `./mvnw -B -f e2e/pom.xml verify` from `app/` to prove the pom works.
5. Report how long each spec takes.

## Editable files
`app/e2e/**` (new). Nothing else. If you need a change elsewhere (frontend selector, backend config, `app/pom.xml`), stop and report the exact change.

## Forbidden
Git writes; editing other files; mocking or intercepting `/api` responses (`page.route`, HAR replay, fixtures of model output); `test.skip`, `.only`, `fixme`, retries; reading `.env` or printing keys; querying `complaints`; generating images or describing photo content; deleting files; killing processes; `cd` into `node_modules`; running the backend Maven build or `ng build` into the shared `dist/`.

## Handoff
Changed files; Red evidence per spec; final Playwright counts for both configs (0 skipped), run times; the order queries; port check after the runs; anything flaky (with the trace path) and what you did about it; any change you need outside `app/e2e/`.
