# Implementation Plan — Hardware Service Decision Copilot (Phases 1–3)

> **Status: APPROVED 2026-12-04 (gate G0).** The human approved the plan and the proposals A-03, A-06, A-08 (direction), A-14 and A-17, and authorized execution. Push, PR and merge still need an explicit request (T33).

| | |
|---|---|
| Plan name (prefix for briefs) | `hsdc` |
| Date | 2026-12-04 |
| Branch | `feature/app_implementation` (exists locally and on `origin`) |
| Specification | [PRD](../PRD.md), [ADR set](../ADR/000-main-architecture.md), [design guidelines](../design-guidelines.md), [root AGENTS.md](../../AGENTS.md), [app/AGENTS.md](../../app/AGENTS.md) |
| Orchestrator | Claude Opus 5.5 (Claude Code CLI session) |
| Delivery | One pull request for the whole application into `main` of the fork `origin` (decided 2026-12-04) |
| Issue tracking | The Status column of the matrix below is the only tracker (decided 2026-12-04). Issues #2–#42 were created on the fork but are not maintained |
| Briefs | `docs/.agent-briefs/hsdc-<task>-<name>.md`, committed (decided 2026-12-04) |

This plan links to requirements instead of copying them. Where a row says "AC-xx", the source of truth is [PRD §6][PRD§6]. Where it names an ADR section, the source of truth is that section.

---

## 1. Current state (inspected 2026-12-04)

### What exists
- `app/` holds only `AGENTS.md`, `CLAUDE.md` (`@AGENTS.md`) and a stale `README.md` (a TypeScript / Next.js scaffolding checklist that does not match the ADR stack). **There is no application code, no build descriptor, no Maven Wrapper and no tests.** This is the "empty scaffold" case: the stack is created by the initialisation steps in [A001§3.1] and [A005§3.1]. Nothing is replaced.
- `docs/PRD.md`, `docs/ADR/000…008`, `app/AGENTS.md` and `app/CLAUDE.md` are **untracked**. Root `AGENTS.md` has an **unstaged** change (the test-strategy table, per [D-008-3][A008§D3]). This work is kept intact and committed in T00.
- `docs/design-guidelines.md`, `assets/design-tokens.json`, `assets/logo.svg`, `assets/favicon.png`, `assets/homepage.png` and the 5 photos in `assets/example-images/` are committed.
- Sample data named by [PRD §8][PRD§8]: `course-materials/exercise-data/{schema.sql,csv/*.csv,kb/*.md}`. Data rows: products 60, customers 800, orders 5042, order_items 6880, complaints 435; 12 product cards. Order statuses: 4639 completed, 386 cancelled, 17 pending. 40 completed Nexon X15 orders are dated 2025-10-01 or later (candidates for flow 4.1).
- `.env.example` lists only `OPENROUTER_API_KEY` and `LLM_MODEL`. No root `.env` exists; `OPENROUTER_API_KEY` and `CONTEXT7_API_KEY` are set in the process environment (values not read).
- `docs/plans/` and `docs/.agent-briefs/` did not exist. `.gitignore` ignores every `.agent-briefs/` folder.

### Commands verified
| Command | Result |
|---|---|
| `java -version` | Temurin 25.0.4.1 LTS |
| `node -v` / `npm -v` | v24.22.1 / 11.19.1 |
| `gh auth status`, `gh repo view` | Logged in. `origin` (fork): ADMIN, Issues **disabled**. `upstream` (trainer): READ, Issues enabled |
| `opencode --version`, `opencode run --help`, `opencode auth list`, `opencode models` | v2.2.5; OpenRouter credentials stored and in env; `openrouter/openai/gpt-6-luna`, `opencode/mimo-v2.6-flash-free` and `opencode/deepseek-v4.1-flash-free` listed |
| `opencode mcp list` | Shows "No MCP servers configured" even with the project `opencode.jsonc` (the command does not list project servers in 2.2.5). Context7 availability is checked with a real `opencode run` instead (T00) |
| Context7 MCP `resolve-library-id` (Spring Boot, OpenCode) | Works (the ADR note "Context7 unavailable" is outdated) |
| `ctx7` CLI | Not installed. Running it through `npx` was blocked by the permission classifier; installing it needs human approval |

### Baseline failures
None can exist yet: there is no build. `.\mvnw` appears in T02. The first baseline is T02's `.\mvnw verify`.

---

## 2. Execution model

### Roles
- **Orchestrator (Opus 5.5):** resolves contradictions, owns shared contracts and hotspot files, writes each brief just before dispatch, reviews every diff, reproduces the checks, runs the full `.\mvnw verify`, stages named paths and commits. It is the only actor that writes the Git index, switches branches or commits.
- **Claude Code subagents:** ad hoc `general-purpose` agents started with the Agent tool and `model: "sonnet"` (Sonnet 5.5) or `model: "haiku"` (Haiku 5.5). No custom role files: every task is one-off and the brief carries the expertise. The harness supports this (the Agent tool has a `model` parameter). If the Agent tool is unavailable, the orchestrator executes the same matrix sequentially.
- **OpenCode headless workers:** research-only rows (reading many docs or files) on `openrouter/openai/gpt-6-luna`, plus one low-stakes data-lookup row on a free model. They never edit repository files.
- **Human:** approves the plan, the PRD diff, the policies and prompts, labels the photos, selects the thresholds with the orchestrator, does the final review and merge.

### Model selection and escalation
| Worker | Used for | Escalate when |
|---|---|---|
| Haiku 5.5 subagent | Small pure functions with an exact, table-like spec (T08, T09, T10, T26, T31) | Two attempts fail their own Red→Green, or the diff violates the brief → Sonnet |
| Sonnet 5.5 subagent | Most implementation rows | Two attempts fail, a concurrency/SSE defect is not understood, or a library API contradicts the ADR → Opus (orchestrator does it or re-briefs) |
| OpenCode GPT-6 Luna | Parallel documentation/repository research (T01a–c) | Output lacks sources or contradicts Context7 → re-run on a Haiku subagent with Context7 MCP |
| OpenCode free model (MiMo V2.6 Flash; check `opencode models` first) | Picking real order IDs for the evaluation set from the CSVs (T22a) | Any pick fails the orchestrator's re-run of the query → do it with a Haiku subagent |
| Opus 5.5 | Shared contracts, integration, reviews, ADR amendments | — |

Independent reviews are done by a **fresh** Opus subagent that receives the diff, the PRD and the ADR links, not the orchestrator's conclusions, plus `/code-review` started by the human.

### Documentation lookup rule (every agent)
1. Tool syntax: `<tool> --help` / `<tool> <command> --help` (`gh`, `opencode`, `.\mvnw`, `npx ng`, `npx playwright`).
2. Library APIs: Context7 (`resolve-library-id` → `query-docs`), matched to the version pinned in the ADR or lockfile. Claude subagents use the Context7 MCP. OpenCode workers get Context7 through the MCP entry in `opencode.jsonc` (verified with a real run in T00).
3. Web search only as a fallback, official vendor pages first.

### OpenCode headless — how to run (PowerShell, repository root)
```powershell
New-Item -ItemType Directory -Force "$env:TEMP\agent-logs" | Out-Null
opencode models | Select-String "gpt-6-luna|free"          # confirm the model id first
opencode run `
  --model openrouter/openai/gpt-6-luna `
  --title "hsdc-T01a" `
  --format json `
  --file docs/.agent-briefs/hsdc-T01a-backend-research.md `
  --auto `
  "Execute the attached brief. Do not edit files. Return only the report the brief asks for." `
  *> "$env:TEMP\agent-logs\hsdc-T01a.jsonl"
```
- **Brief:** passed as an attached file with `--file`; the message only says to execute it.
- **Model:** `--model provider/model` (`openrouter/openai/gpt-6-luna`, or a free model such as `opencode/mimo-v2.6-flash-free`).
- **Permissions:** `--auto` approves every permission that is **not explicitly denied**, including rules whose effect is `ask`, so it is used only together with the repository-root `opencode.jsonc` added in T00. It denies `edit`, `shell`, `execute` (Code Mode), `generate_image`, `question`, `external_directory` and reading `.env*`. Research workers can only read, glob, grep, fetch the web and call Context7. Verified on 2026-12-04: with only `edit` denied and shell on `ask`, a worker created a file through `printf > file`; with the final file it could not write anything, and it read files and called Context7.
- **Output and logs:** JSON events to `%TEMP%\agent-logs\` (outside the repository, never committed). OpenCode's own log: `~/.local/share/opencode/log/opencode.log`. The orchestrator copies only the final conclusions into the brief's handoff section.
- **Parallel runs:** start each `opencode run` in its own terminal or as a background job; every run gets its own `--title`.

### Claude subagent dispatch
- Agent tool, `subagent_type: "general-purpose"`, `model: "sonnet"` or `"haiku"`, prompt = "Read and execute `docs/.agent-briefs/hsdc-<task>-<name>.md`. Report as its Handoff section requires." No `isolation: "worktree"` (the project settings ask before worktrees; this plan uses one checkout).
- Concurrent rows are listed in each brief ("work running at the same time, do not touch: …").

### Brief contents (compiled just before dispatch)
Each brief is self-contained: goal and observable outcome; links to the PRD/ADR anchors from the matrix (traceability only); **excerpts** of the contracts the worker needs (DTOs, enums, signatures, tables), predecessor outputs and real captures; the exact editable files; files it may read; concurrent work; ordered steps starting with the failing test; test inputs and expected results; the targeted Red/Green command; forbidden actions (no Git index writes, no mocks of LLM/Jev/OpenRouter, no skips, no `course-materials/` browsing beyond the named data files); the Handoff format (changed files, commands run with output, observed results, contradictions found). The worker cannot change scope or accept its own work.

### Verification policy
- **Evidence** is only the full `.\mvnw verify` in `app/`, run by the orchestrator, one run at a time (ports 8080/4200, `target/` and the database are shared). See [A008§3.1] and [D-09][A000§D09].
- **Red/Green feedback** inside a task may use targeted commands (for example `.\mvnw -pl backend test -Dtest=RuleEngineTest`, `npx ng test --watch=false --include=…`). They are never reported as verification (A-06, approved).
- **Runtime changes** also need manual QA per [root AGENTS.md → Manual QA][AG-QA] and [A008§3.5], with screenshots compared to `assets/homepage.png` and the tokens.
- **Startup** is recorded separately from compilation and tests (`.\mvnw -pl backend spring-boot:run` → "Started", `GET /api/config` = 200; `npx ng serve` → page renders).
- **Counts:** every verify report lists tests run/failed/skipped per layer (Surefire, Failsafe, Vitest, Playwright). Skips must be 0.

### Mocks and captures
- LLM, Jev and OpenRouter are never mocked, stubbed or recorded ([A008§3.6]). E2E and manual QA use the real stack.
- No unit or integration test mocks an external endpoint, so no endpoint mock needs a capture. Mockito stubs of *internal* repositories in unit tests take their row shapes from a real query on the migrated sample database; the query, date and result are recorded in the brief.
- T05 captures one real Chat Completions structured response and one real Decisions API response (status, headers without credentials, body) into its brief, as documentation of the shape that the pure validators (T12) are written against. The capture is never loaded by a test and never committed under `src/` ([TAC-002-02 / TAC-02][A000§TAC]).

---

## 3. Phases

| Phase | Goal | Rows | Exit gate |
|---|---|---|---|
| 0 | Docs aligned, plan and research committed | T00, T01a–c, H0 | Human approves PRD diff (H0) |
| 1 | Build frame: backend scaffold, DB, contracts, OpenRouter clients | T02–T05 | `.\mvnw verify` green, app starts, preflight works against real endpoints |
| 2 | Deterministic core and Polish resources | T06–T11, H1a | Unit suites green; policies/prompts approved by the human |
| 3 | Model stages, pipeline, chat (backend Phase 1 complete) | T12–T16 | Real-endpoint ITs green for every stage, retry and chat |
| 4 | Frontend Phase 1 | T17–T20 | Manual QA of both screens matches the brand |
| 5 | E2E, evaluation, thresholds, Phase 1 acceptance | T21, T22a–b, H1b, T23, T24 | Gate G1: AC-01…AC-50 evidenced, eval gates met |
| 6 | PRD Phase 2 — analytics chat | T25–T30 | AC-51…AC-58 evidenced |
| 7 | PRD Phase 3 — override statistics | T31–T32 | AC-59 evidenced |
| 8 | Final acceptance, PR, cleanup | T33, T34 | Definition of Done (§7) |

T25, T26 and T31 are pure or SQLite-only and may start early when workers are idle, but Phase 1 rows always take priority (see fallback §6).

---

## 4. Dependency matrix (authoritative)

Status values: `todo`, `in progress`, `review`, `done`, `blocked`. The `#n` after a status is the (unmaintained) GitHub issue created for the row. "verify" = full `.\mvnw verify` by the orchestrator. "QA" = manual QA with screenshots. Every commit message follows `Area: summary` and ends with the attribution line.

| Task | Observable outcome | PRD/ADR links | Prerequisites | Owner/model | Editable files | Verification and handoff | Status |
|---|---|---|---|---|---|---|---|
| **T00** Align docs and repo hygiene | PRD matches the ADR decisions; briefs are committable; OpenCode is safely configured; stale `app/README.md` no longer points agents at Next.js | [D-08][A000§D08], [PRD §11.3][PRD§11.3], [PRD §11.4][PRD§11.4], [A003§3.5], [PRD §3][PRD§3] (P2), [A000§2] | Plan approved | Orchestrator (Opus): shared documents and config | `docs/PRD.md` (AC-21, §11.3, §11.4 clarifications 4b/6/hard-rule next step, P2 wording per A-03), `.gitignore` (`!docs/.agent-briefs/`, `app/backend/data/`), `app/README.md` (short pointer to `app/AGENTS.md`), `opencode.jsonc` (permissions + Context7 MCP), `docs/plans/hsdc-implementation-plan.md` | Diff review; link/anchor check script; `git check-ignore docs/.agent-briefs/x.md` returns nothing; `opencode mcp list` shows context7. Hand the PRD diff to H0. Commits: `Docs: add PRD, ADR set and app agent rules` (existing untracked files + root AGENTS.md change, unchanged), `Docs: align PRD with ADR decisions`, `Chore: commit agent briefs and configure OpenCode workers`, `Docs: add implementation plan` | done · #2 |
| **H0** Approve PRD diff | Human accepts or edits the T00 PRD diff | as T00 | T00 | Human | `docs/PRD.md` (review) | Approval recorded in the T00 issue. Blocks T06, T07, T11 | done (approved 2026-12-04) · #3 |
| **T01a** Research: backend libraries | Verified facts + Context7 IDs: Initializr dependency ids for Boot 4.2.0; openai-java 4.117 structured outputs, `putAdditionalBodyProperty`, streaming `ChatCompletionAccumulator`; Jackson 2 (openai-java) next to Jackson 3 (Boot 4); `RestClient` with JDK client; Flyway Java migrations on SQLite; sqlite-jdbc read-only open mode | [A000§2], [A001§3.1], [A002§3.1], [D-002-1][A002§D1], [A004§3.1] | T00 (opencode.jsonc) | OpenCode **GPT-6 Luna** — reads many docs cheaply; runs in parallel with T01b/c | none (read-only); report goes into the brief's Handoff | Report with source URL + Context7 ID per fact; orchestrator spot-checks 3 facts in Context7 and copies the IDs into [A000§2] tables (commit `Docs: record Context7 IDs`) | done · #4 |
| **T01b** Research: frontend libraries | Verified facts: `@angular/cli@22.3 new` flags; `ng add @angular/material`; `theme-color` schematic; fetch backend `DownloadProgress.partialText`; ngx-markdown 22.1 + marked 18 setup and sanitisation; Vitest builder `--include`; Angular build warnings → failure (budgets) | [A005§3.1], [A005§3.5], [D-005-2][A005§D2], [A005§8] | T00 | OpenCode **GPT-6 Luna** (parallel with T01a/c) | none | As T01a; results feed T17–T20 briefs | done · #5 |
| **T01c** Research: test tooling | Verified facts: Failsafe + JUnit 6 `LauncherSessionListener` registration via system property; failing a run on skipped/aborted tests (JUnit, Vitest, Playwright `forbidOnly`); `exec-maven-plugin` with `npm.cmd`/`npx.cmd` on Windows; Playwright `webServer` array, env inheritance, and whether `webServer` can differ per project (A-08) | [A008§3.1], [A008§3.2], [A008§3.4] | T00 | OpenCode **GPT-6 Luna** (parallel with T01a/b) | none | As T01a; the P08 answer decides the proposed ADR-008 amendment (A-08) before T21 | done · #6 |
| **T02** Backend scaffold and build frame | `app/mvnw verify` builds an empty Spring Boot 4.2 app; app starts; all config properties bind with ADR defaults | [A001§3.1], [A001§3.5], [A000§7], [A000 repo structure][A000§repo], [D-01][A000§D01] | T00, T01a | Sonnet 5.5 subagent — generated scaffold plus careful Maven edits; the pom security hook runs on each pom edit | `app/pom.xml` (modules: backend only), `app/mvnw`, `app/mvnw.cmd`, `app/.mvn/**`, `app/backend/**` (generated + `config/AppProperties*`, `application.yml` with **every** property from A001§3.5, Failsafe plugin config incl. the preflight listener system property left commented until T05), `.env.example` | Red first: `AppPropertiesTest` (business date default 2026-07-01, thresholds 0.80, invalid date fails binding). Orchestrator: `.\mvnw -v`, verify (counts), startup "Started" + `GET /actuator/health` 200 recorded separately. Commit `Backend: scaffold Spring Boot app and Maven aggregator` | done · #7 |
| **T03** Persistence and sample data | Fresh SQLite file gets V1–V4; sample row counts equal the CSVs; writer pool 1 + read-only pool 4; WAL reads during writes | [A004§3.1], [A004§3.2], [A004§4], [D-004-1][A004§D1], [A004§8] | T02 | Sonnet 5.5 subagent | `app/backend/src/main/java/**/persistence/**`, `**/sampledata/SampleDataRepository*`, `src/main/resources/db/migration/V1__*.sql`…`V4__*.sql`, `src/main/java/db/migration/V2__*.java`, matching tests | Red first: `FreshDatabaseIT` (60/800/5042/6880/435), `ReadOnlyAppDataSourceIT`, `WalConcurrencyIT`, missing data dir → startup fails naming `APP_SAMPLE_DATA_DIR`. Real SQLite temp file per class. Verify + startup. Commit `Backend: SQLite persistence and sample-data import` | done · #8 |
| **T04** Shared contracts (serialized) | Frozen `common` types + `GET /api/config` returning Polish labels; ProblemDetail mapping | [A001§4], [A001§5] (`GET /api/config`), [A000§4], AC-02, AC-03, AC-48, AC-49 | T02 | Sonnet 5.5 subagent, reviewed line-by-line by the orchestrator (contract owner) | `**/common/**` (all enums of A001§4, Polish labels, `RuleId`, `RuleOutcome`, `RuleResult`, `Judgment`, `ImageDescription`, `Proposal`, `ImageFormat`, error codes), `**/config/ConfigController*`, `ConfigResponse`, `**/common/ApiExceptionHandler*`, tests | Red first: `ConfigControllerTest` (exact 7 categories AC-02, reason lists AC-03, stage/decision/next-step labels), `ReasonCategoryMappingTest` (codes ↔ sample strings). Verify + startup + `GET /api/config`. Commit `Backend: shared domain contracts and config endpoint`. **After this commit `common/**` changes only through the orchestrator** | done · #9 |
| **T05** OpenRouter clients, preflight, real-API spike | Preflight passes against real OpenRouter (key, model ids, image modality, 1 chat + 1 Decisions call) and fails naming a bad model; structured output parses through openai-java; Decisions call with an image asset works | [A002§3.1], [D-002-1][A002§D1], [D-05][A000§D05], [A008§3.2], [A008§8] | T02, T01a | Sonnet 5.5 subagent; escalate to Opus if structured-output parsing fails (ADR review trigger) | `**/llm/client/**` (`OpenRouterChatClient`, `JevClient`, DTOs), `**/llm/ModelCallLogger*`, `**/llm/preflight/**`, `src/test/java/**/preflight/PreflightLauncherListener*`, `src/test/resources/META-INF/services/…` (if T01c says so), Failsafe property line in `app/backend/pom.xml` (only that line) | Red first: `PreflightIT` with a nonexistent `JEV_MODEL` must fail naming it; then `ChatStructuredOutputIT`, `JevDecisionsIT` (phone-2.jpeg as asset). Handoff: verbatim real response captures (no key) in the brief. Verify; startup fails without key (checked by unsetting it in a child shell). TAC-002-01 asserted on built requests. Commit `Backend: OpenRouter clients and preflight` | done · #10 |
| **T06** Rules R1–R7 and known-issue catalogue | Every rule returns its allowed results with inputs; boundaries day 14/15 and month 24/25 correct; R6 batch logic and catalogue integrity enforced | [PRD §11.2][PRD§11.2], [A003§3.1], [A003§3.2], [A003§3.3], [D-003-1][A003§D1], AC-15…AC-20 | T04, H0 | Sonnet 5.5 subagent (parallel with T07–T11, T14) | `**/rules/**`, `src/main/resources/knowledge/known-issues.yaml`, `src/test/java/**/rules/**` | Red first: all ADR-003 §8 rule rows + `KnownIssueCatalogueIntegrityTest` (reads the 12 cards from `APP_SAMPLE_DATA_DIR`), TAC-003-01/03. Verify. Human skims the catalogue (A003§3.3 "reviewed by the team") during T06 review. Commit `Backend: rule engine and known-issue catalogue` | done · #11 |
| **T07** Decision precedence and thresholds | One total pure function reproduces every row of A003§3.5 incl. clarifications; hard rules never overridden | [PRD §11.4][PRD§11.4], [A003§3.4], [A003§3.5], [D-003-2][A003§D2], AC-23…AC-25 | T04, H0 | Sonnet 5.5 subagent; **mandatory independent Opus review** (AC-46 100% gate depends on it) | `**/decision/**`, `src/test/java/**/decision/**` | Red first: table-driven `DecisionPrecedenceTest` (one row per step and trigger), reason-code meta-test (TAC-003-02), property test for TAC-003-04, history-ignored test. Verify. Commit `Backend: decision precedence and thresholds` | done (Opus-reviewed) · #12 |
| **T08** Image normalisation | Magic-byte detection, resize ≤1568 px, JPEG q0.85, WebP self-check at startup | [D-06][A000§D06], [D-001-3][A001§D3], AC-12, AC-13 | T02, T04 | Haiku 5.5 subagent — exact byte-level spec; escalate to Sonnet on ImageIO plug-in issues | `**/imaging/**`, `src/test/java/**/imaging/**` | Red first: the 5 real photos (4 JPEG incl. `laptop-1.png`, 1 WebP), text bytes renamed `.png`, 10 MB + 1 built in the test, resize cases, TAC-001-04/05. Verify + startup self-check. Commit `Backend: image detection and normalisation` | done · #13 |
| **T09** Number guard, injection detector, message assembler | Exact first-message structure; numbers checked against rule values; injection phrases detected | [A002§3.4] (assembly), [A002§3.5], [A002§3.6], [D-002-2][A002§D2], AC-18, AC-26…AC-29, AC-31 | T04 | Haiku 5.5 subagent — pure string functions with exact expected output | `**/llm/guard/**` (`NumberGuard`, `InjectionDetector`, `MessageAssembler`), `src/main/resources/knowledge/injection-phrases.txt`, tests | Red first: ADR-002 §8 unit rows (number guard, injection, section order, closing line verbatim). Verify. Commit `Backend: message assembly and output guards` | done · #14 |
| **T10** Submission validator | Every field error is the exact PRD string | [A001§5] (`POST /api/cases` validation), [D-001-2][A001§D2], AC-03, AC-04, AC-09…AC-12 | T04 | Haiku 5.5 subagent | `**/cases/validation/**`, tests | Red first: one test per message (TAC-001-03), purchase date = business date valid, reason vs type. Verify. Commit `Backend: case submission validation` | done · #15 |
| **T11** Policies and prompt templates (Polish) | Two policies and the scenario prompts exist, load at startup and contain the ADR-mandated content; a missing file fails startup | [D-10][A000§D10], [A003§3.6], [A002§3.2], [A002§3.4], [A002§3.7], [PRD §11.5–11.8][PRD§11.5], AC-30 | T04, H0 | Sonnet 5.5 subagent (Polish writing) → **human review H1a** | `src/main/resources/policies/*.md`, `src/main/resources/prompts/{image-return,image-complaint,agent-return,agent-complaint,chat}.md`, `**/llm/prompt/PromptLibrary*`, tests | Red first: `PromptLibraryTest` (all files present, placeholders filled, missing file → startup failure), checklist test that each policy mentions the A003§3.6 items. Verify + startup. Commit after H1a: `Backend: policies and prompt templates` | done · #16 |
| **H1a** Review policies and prompts | Human approves the Polish policies/prompts | [D-10][A000§D10] | T11 | Human | review only | Approval in the T11 issue | done (accepted 2026-12-04) · #17 |
| **T12** Stages IMAGE and JEV | Real image descriptions for every photo and scenario; Jev returns 4 valid judgments; invalid answers fail closed | [A002§3.2], [A002§3.3], [D-08][A000§D08], AC-13, AC-21, AC-22, AC-30 | T05, T08, T11, T04 | Sonnet 5.5 subagent (parallel with T13, T14) | `**/llm/image/**`, `**/llm/jev/**` (request builder, `JevJudge`, `JevAnswerValidator`), tests | Red first: unit `ImageRequestIsolationTest` (TAC-002-02), `JevAnswerValidatorTest` built from the T05 capture shape, `JevRequestTest` (TAC-002-03); then ITs: 5 photos × 2 prompts, Jev contract per photo and without image. Verify. Commit `Backend: image analysis and Jev stages` | done · #18 |
| **T13** Stage AGENT | First message per scenario has the code-assembled structure, cites rules, quotes R6, raises conflict/injection | [A002§3.4], [A002§3.5], [A002§3.6], [PRD §11.6][PRD§11.6], AC-26…AC-31 | T05, T07, T09, T11 | Sonnet 5.5 subagent (parallel with T12, T14) | `**/llm/agent/**` (`DecisionAgent`, dossier builder, output schema), tests | Red first: dossier builder unit test (untrusted block, no dates computed by model); ITs for flows 4.1, 4.3, 4.4, 4.5, 4.6 dossiers (TAC-002-05). Verify. Commit `Backend: decision agent stage` | done · #19 |
| **T14** Order lookup, case storage, final decision, case view | `GET /api/orders/{n}`, `GET /api/cases/{id}`, `/image`, `POST /decision` work on SQLite with the A001 rules | [A001§5], [A001§3.3], [A004§5], AC-04…AC-08, AC-37…AC-42 | T03, T04 | Sonnet 5.5 subagent (parallel with T06–T13) | `**/sampledata/OrderLookupService*`, `**/sampledata/OrderController*`, `**/cases/persistence/**` (Case, StageRun, ChatMessage, CaseImage repositories), `**/cases/view/**` (`CaseQueryController`, `CaseView` assembler), `**/cases/decision/**` (`CaseDecisionController`, `FinalDecisionService`), tests | Red first: `OrderLookupIT` (1/2/3 items, unknown → exact 404 text, cancelled/pending, ≤2 s TAC-001-07), `HistoryQueryIT`, `CaseRoundTripIT`, `FinalDecisionIT` (409/400 strings, `differsFromProposal`). Real temp SQLite. Verify + startup + curl evidence. Commit `Backend: order lookup, case storage and final decision` | done · #20 |
| **T15** Case pipeline, submission and retry (SSE) | Valid submit streams `case`, 4×(STARTED, COMPLETED), `done`; disconnect does not stop it; real failure → FAILED with rules; retry reruns only failed+later stages | [A001§3.3], [A001§3.4], [D-001-1][A001§D1], [A000 sequences][A000§9], AC-14, AC-42…AC-44, flows [4.1–4.8][PRD§4] | T06, T07, T10, T12, T13, T14 | Sonnet 5.5 subagent; escalate to Opus on SSE/virtual-thread defects. **Critical path** | `**/cases/pipeline/**` (`CasePipeline`, stages, `StageEventSink`), `**/cases/submit/CaseSubmissionController*`, tests | Red first: `SubmitStreamIT` (TAC-001-01, `phone-1.jpg`), `DisconnectIT` (TAC-001-02), `StageFailureIT` (`app.timeouts.jev=1ms`; invalid `IMAGE_MODEL`), `RetryIT` (TAC-001-06), `InjectionEndToEndIT` (day-15 return). Verify + startup + one real `curl.exe -N` submission recorded. Commit `Backend: case pipeline with SSE submission and retry` | done · #21 |
| **T16** Case chat | Streamed replies with read-only tools, stop saves partial text, off-topic rule, number note | [A002§3.7], [A002§3.5], [PRD §11.7][PRD§11.7], AC-33…AC-36, AC-41 | T15, T05, T09, T11 | Sonnet 5.5 subagent | `**/chat/**` (`ChatController`, `CaseChatService`, `ChatTools`), tests | Red first: `ChatToolsTest` (no customer-id argument, TAC-002-06) on real SQLite rows; ITs: history question → `tool` event + first delta ≤10 s, off-topic sentence, stop → `stopped`, 2001 chars → 400 text, 409 on concurrent send. Verify + startup + `curl.exe -N` evidence. Commit `Backend: streamed case chat with read-only tools` | done · #22 |
| **T17** Frontend scaffold, theme, shell, core services | Angular 22 app with brand theme, header (logo, name, "Data biznesowa: …"), phase-aware nav, `ConfigService`, `SseClient`; frontend module in the Maven reactor | [A005§3.1], [A005§3.2], [A005§3.3], [A005§3.5], [A005§3.7], [design guidelines][DG], AC-48, AC-49 | T02, T04, T01b | Sonnet 5.5 subagent (can run parallel with T06–T16) | `app/frontend/**` (generated, `proxy.conf.json`, `styles.scss`, generated palette, `public/` logo+favicon, `core/**`, shell), `app/frontend/pom.xml`, `package-lock.json`; `app/pom.xml` module line **applied by the orchestrator** | Red first: shell spec (AC-49 text, phase2=false hides *Analityka*), `SseClient` spec (split chunks, missing `done`, problem+json), config-failure page. Verify (frontend layer counts) + `npx ng serve` startup + QA screenshot of the shell vs `assets/homepage.png`. Commit `Frontend: Angular scaffold, brand theme and core services` | done · #23 |
| **T18** New-case page | Form per AC-01…AC-14 with order lookup, autofill, warnings, history, image preview, stage progress, navigation to the case | [PRD §9.1][PRD§9.1], [A005§3.4], [A005§3.6], [D-005-2][A005§D2], AC-01…AC-14 | T17, T14, T15 | Sonnet 5.5 subagent (parallel with T19, T20) | `app/frontend/src/app/features/new-case/**`, `shared/stage-progress/**`, route snippet handed to orchestrator | **First step: proxy SSE spike** (real submission through `ng serve`; stage events arrive incrementally; else apply the D-005-2 fix and report). Red first: component specs from A005§8 (field order, reasons per type, messages, warnings). Verify + QA: flows 4.1 form part, 4.7 with real photos, screenshots. Commit `Frontend: new-case form with order lookup and stage progress` | done · #24 |
| **T19** Case page: decision panel, decisions, retry | Panel sections 1–6, decision controls per next step, saved-decision view, error state with *Spróbuj ponownie* | [PRD §9.2][PRD§9.2], [A005§3.6], AC-32, AC-37…AC-41, AC-43, AC-44 | T17, T14, T15 | Sonnet 5.5 subagent (parallel with T18, T20) | `app/frontend/src/app/features/case/**`, `shared/probability-bar/**`, `shared/status-badge/**`, route snippet to orchestrator | Red first: decision-controls spec per next step/status, probability bar a11y (0.734 → "73%"). Verify + QA: confirm, override (flow 4.9), failure+retry (backend started with `APP_TIMEOUTS_JEV=1ms`, then normal), screenshots. Commit `Frontend: case screen decision panel` | done · #25 |
| **T20** Chat components on the case page | Streaming chat with tool chips, Stop, *Ponów*, Markdown first message with Konflikt styling | [PRD §9.2][PRD§9.2], [A005§3.6], [D-005-3][A005§D3], AC-33…AC-36 | T17, T16; mount step after T19 commit | Sonnet 5.5 subagent | `app/frontend/src/app/shared/chat/**`; after T19: the mount lines in `features/case/case-page.*` | Red first: chat specs (incremental deltas, stop unsubscribes, 2000 counter, user text not rendered as HTML). Verify + QA: real question, incremental rendering (TAC-005-03), stop, reload restores (AC-37), screenshots. Commit `Frontend: streaming case chat` | done · #26 |
| **T21** E2E harness and Phase 1 E2E | Playwright on a fresh real stack: P01–P08 and P11 (Phase 1 screens) pass | [A008§3.4], TAC-008-04, flows [4.1–4.9][PRD§4] | T18, T19, T20, T01c, A-08 decided | Sonnet 5.5 subagent | `app/e2e/**` (`package.json`, lockfile, `playwright.config.ts`, failure config per A-08, `tests/p01…p08,p11*.spec.ts`), `app/e2e/pom.xml`; `app/pom.xml` module line by orchestrator | P01 uses a real Nexon X15 order from 2025-10-01+ (query recorded). Red first: run each spec before its missing selector/behaviour exists where possible; otherwise demonstrate the assertion catches a controlled defect, then revert. Verify (Playwright counts, 0 skipped, `forbidOnly`). Commit `E2E: Playwright suite for Phase 1 on the real stack` | todo · #27 |
| **T22a** Evaluation case data | `eval-cases.yaml` with 33 cases E01–E33, real order ids with their queries as comments; HUMAN_IMAGE expectations left for the human | [A008§3.3], AC-45 | T03; T15 for dry runs | Order-id picks: OpenCode **free model** (MiMo V2.6 Flash) reading the CSVs; YAML authoring: Sonnet 5.5 subagent | `app/backend/src/test/resources/eval/eval-cases.yaml` | Orchestrator re-runs every order query; labels written from policies only, never from `complaints.decision` (PRD §8). Handoff to H1b. No commit yet | done · #28 |
| **H1b** Label photos and HUMAN_IMAGE cases | `eval-image-labels.yaml` for the 5 photos; expected values for E01, E09, E13, E16, E27, E28, E29, E33 | [A008§3.3], [A008§9] Q-008-1 | T22a (photo labels may start right after T02) | Human — looks at the photos; nothing about their content goes into prompts | `app/backend/src/test/resources/eval/eval-image-labels.yaml`, HUMAN_IMAGE fields in `eval-cases.yaml` | If no photo is `visibleUserDamage: no`, stop and decide on adding real photos (never generated). Blocks T22b | done (drafted by Claude, confirmed by the user) · #29 |
| **T22b** EvalIT, report and gates | Full evaluation inside verify: gates 100/100/90 %, no hard rule overridden, report with per-category errors and the threshold sweep | [A008§3.3], [D-008-1][A008§D1], AC-45…AC-47, TAC-008-03 | T22a, H1b, T15 | Sonnet 5.5 subagent | `app/backend/src/test/java/**/eval/**` | Red first: `EvalIT` fails on an unlabelled case and on a deliberately wrong expected value (then reverted). Verify (eval report in `target/eval/`, cost and p90 latency recorded). Commit `Backend: evaluation set and gated EvalIT` (includes the YAML files) | in progress · #30 |
| **T23** Threshold selection | Thresholds chosen on the sweep, documented, defaults updated | [A003§3.4], [A008§3.3], AC-23, AC-47, TAC-008-05, Q-008-2 | T22b green | Orchestrator (Opus) + Human decision | `docs/eval/<date>-eval-report.md`, `docs/eval/threshold-selection.md`, thresholds in `application.yml` | Verify with the new defaults green; if p90 > 60 s, human decides Q-008-2 (proposed ADR change, not a silent tweak). Commit `Docs: select Jev thresholds on the evaluation set` | todo · #31 |
| **T24** Phase 1 acceptance gate (G1) | Every AC-01…AC-50 has evidence (test name, E2E id or QA screenshot); independent review findings fixed | [PRD §6][PRD§6], [A000§TAC], [AG-QA] | T21, T23 | Orchestrator + fresh **Opus** reviewer subagent + human (`/code-review`) | AC evidence table appended to this plan; fixes go through new rows | Verify on head; QA of flows 4.1–4.9 with screenshots vs brand; TAC-02 search (no WireMock/MockWebServer/fixtures), TAC-03 skip counts, TAC-05 key not in logs. No PR yet (single PR at the end) | todo · #32 |
| **T25** SELECT guard | Guard accepts/rejects exactly the A006 cases | [A006§3.2], [D-006-1][A006§D1], AC-54 | T04 | Sonnet 5.5 subagent (security-relevant) | `**/analytics/guard/**`, tests | Red first: ADR-006 §8 accept/reject rows incl. comment-hidden `;`, `WITH … DELETE`, denied identifiers, 5001 chars. Verify. Commit `Backend: analytics SELECT guard` | in progress · #33 |
| **T26** Periods, ambiguity, show-SQL intent, correction policy, error translator | Deterministic Phase 2 helpers per A006 | [A006§3.1], [A006§3.4], [D-006-2][A006§D2], AC-53, AC-57 | T04 | Haiku 5.5 subagent (parallel with T25, T27) | `**/analytics/{period,intent,policy,errors}/**`, `src/main/resources/knowledge/analytics-period-terms.txt`, tests | Red first: ambiguity, period catalogue (2026-07-01 and 2026-01-15), correction policy, translator rows. Verify. Commit `Backend: analytics period and policy helpers` | in progress · #34 |
| **T27** V5, analytics data source, executor, audit | Read-only `query_only` DS, 5 s cancel, row limit 200 + truncation, append-only audit, `v_cases` without free text | [A004§3.1], [A004§3.2] (V5), [A006§3.3], [D-004-3][A004§D3], AC-51, AC-55, AC-56, AC-58 | T03 | Sonnet 5.5 subagent | `src/main/resources/db/migration/V5__*.sql`, `**/analytics/exec/**`, `**/analytics/audit/**`, `**/analytics/AnalyticsDataSourceConfig*` (package-private bean), tests | Red first: SQLite ITs: writes fail (TAC-004-03), recursive CTE cancelled ≤5.5 s (TAC-006-02), 200/201 rows, `v_cases` columns, no update/delete on audit (TAC-004-05). Verify. Commit `Backend: read-only analytics executor and audit log` | todo · #35 |
| **T28** Analytics agent, conversation service and API | Flow 4.10 end to end against the real model; show-SQL from audit; out-of-data answer; 404 when disabled | [A006§3.4], [A006§3.5], [A006§5], [PRD §4.10][PRD§4], AC-51…AC-58 | T05, T25, T26, T27 | Sonnet 5.5 subagent | `**/analytics/agent/**`, `**/analytics/AnalyticsController*`, `**/analytics/AnalyticsConversationService*`, `src/main/resources/prompts/analytics.md` | Red first: conversation-service unit test of loop control with the real guard/executor and SQLite (no model), then ITs: flow 4.10, "pokaż SQL" byte-identical (TAC-006-05), ambiguous → no audit row (TAC-006-04), margin question. Verify + startup with `APP_PHASE2_ENABLED=true`. Commit `Backend: analytics chat agent and API` | todo · #36 |
| **T29** Analytics UI | Chat page with example chips, tables, truncation caption, *Pokaż SQL*, clarification quick replies, *Nowa rozmowa* | [PRD §9.3][PRD§9.3], [A005§3.6] | T17, T28 | Sonnet 5.5 subagent | `app/frontend/src/app/features/analytics/**`, route snippet to orchestrator | Red first: component specs. Verify + QA with phase 2 enabled, screenshots. Commit `Frontend: analytics chat page` | todo · #37 |
| **T30** Analytics E2E | P09 passes on the real stack; P11 covers *Analityka* | [A008§3.4] | T21, T29 | Sonnet 5.5 subagent | `app/e2e/tests/p09*.spec.ts`, P11 allowlist additions | Verify. Commit `E2E: analytics chat flow` | todo · #38 |
| **T31** Override statistics backend | `GET /api/stats/overrides` with exact metric definitions and 400 messages | [A007 metric definitions][A007§metrics], [A007§5], AC-59 | T14 | Haiku 5.5 subagent — exact arithmetic spec; escalate to Sonnet on SQL issues | `**/stats/**`, tests | Red first: ADR-007 §8 rows on real SQLite (10-case dataset via the app repositories), TAC-007-01…03. Verify + startup with phase 3 on. Commit `Backend: override statistics` | todo · #39 |
| **T32** Statistics UI and E2E | Page with date range, summary line, 3 tables, empty state; P10 passes | [PRD §9.4][PRD§9.4], [A005§3.6], [A008§3.4] | T17, T31, T21 | Haiku 5.5 subagent for the page (escalate to Sonnet); P10 spec by the same worker | `app/frontend/src/app/features/stats/**`, `app/e2e/tests/p10*.spec.ts`, route snippet to orchestrator | Red first: component spec. Verify + QA screenshots. Commit `Frontend: override statistics page` | todo · #40 |
| **T33** Final acceptance and pull request | All phases evidenced on one head; reviews resolved; one PR open | [§7 DoD](#7-definition-of-done-whole-plan), [AG commit rules][AG-commit] | T24, T30, T32 | Orchestrator + fresh **Opus** reviewer + human (`/code-review`, `/security-review`) | fixes only through new rows; PR description | Verify (counts, cost, duration), full QA of every screen vs brand, AC-51…AC-59 evidence added. `git push` and `gh pr create --base main` **only after the human asks**. PR body ends with the attribution line | todo · #41 |
| **T34** Cleanup | Plan and briefs removed after merge | Prompt rule "leftover plans distract agents" | PR merged | Orchestrator | delete `docs/plans/hsdc-implementation-plan.md`, `docs/.agent-briefs/hsdc-*` | `git status` clean; commit `Docs: remove completed implementation plan and briefs` | todo · #42 |

### Critical path
`T00 → H0 → T02 → T04 → T07 → T13 → T15 → T16 → T20 → T21 → T22b (needs H1b) → T23 → T24 → T33`.
T05 → T12/T13 and T11 → H1a run beside it and must finish before T13/T15. The longest human-dependent wait is H1b (photo labels); start the photo-label half right after T02.

### Parallel waves (disjoint files)
| Wave | Rows in parallel | Shared inputs (read-only) |
|---|---|---|
| A | T01a, T01b, T01c | ADRs |
| B | T03, T04, T05 (after T02) | `application.yml`, backend `pom.xml` (owned by T02, read-only here; T05 changes one Failsafe line via the orchestrator) |
| C | T06, T07, T08, T09, T10, T11, T14, T17 (after T04) | `common/**` (frozen) |
| D | T12, T13 (after T05, T11, T07/T09) | prompts, `common/**` |
| E | T18, T19, T20-components (after T15/T16) | frontend `core/**`, `app.routes.ts` (orchestrator) |
| F | T25, T26, T27, T31 (idle capacity only) | `common/**`, migrations V1–V4 |

### Shared-file hotspots (orchestrator-only after their first commit)
- `app/pom.xml` (module list), `app/backend/pom.xml` (dependencies, Failsafe; each edit triggers the PreToolUse security-review hook in `.claude/settings.json`).
- `app/backend/src/main/resources/application.yml`, `.env.example`.
- `**/common/**` (contracts), `db/migration/**` (never edit an applied migration; add a new version).
- `app/frontend/src/app/app.routes.ts`, `app.config.ts`, `styles.scss`, `package.json`/`package-lock.json` (npm installs serialized), `features/case/case-page.*` (T19 then T20).
- `app/e2e/playwright.config.ts` (T21 owns).
- Runtime: ports 8080/4200, the SQLite file and `target/` — one `verify` or QA session at a time.

---

## 5. Failure and rollback handling

- **Worker result rejected:** the orchestrator restores the worker's files with `git restore -- <named files>` and lists new untracked files with `git clean -n -- <paths>`; deleting them needs the human's OK (`rm` is denied in project settings). The brief is corrected and re-dispatched, or the row escalates (§2).
- **Committed defect:** `git revert <commit>` (no `reset --hard`, which is denied). A failing assertion is investigated in production code first; tests are never weakened (root AGENTS.md TDD rules).
- **Provider outage or model change** (OpenRouter, Jev alpha endpoint): verify stays red and nothing is committed; no mocks, no skips. If Jev's Decisions API is down for more than a day, the human decides on the documented fallback ([A002 §3.8][A002§3.8]) as an ADR status change.
- **Evaluation flakiness:** investigate per [D-008-1][A008§D1]; never lower gates. More than 1 in 10 flaky runs → add cases or revisit thresholds (T23), not gates.
- **Cost/time overrun:** D-09 review trigger (> 20 min or > USD 1 per verify) → stop and ask the human.
- **Contradiction found by a worker:** it stops, reports; the orchestrator decides or asks the human; architecture changes go into a proposed ADR amendment, not into code.

## 6. Smaller fallback if time, tools or model access run out

1. Drop Phase 3 (T31–T32), then Phase 2 (T25–T30); keep flags `app.features.phase2/3=false`. Phase 1 (T00–T24) plus T33 remains a complete MVP per [PRD §1][PRD§1].
2. No Claude subagents: the orchestrator executes the same matrix sequentially; waves become a serial order.
3. No OpenCode: T01a–c run as Haiku subagents with Context7 MCP; T22a picks are made by a Haiku subagent.
4. No OpenRouter access: only deterministic rows (T06–T10, T14, T25–T27, T31) can continue; nothing that needs verify evidence is committed until access returns. Fakes are not a fallback.
5. Not allowed as fallback: shrinking the evaluation set below AC-45, lowering AC-46 gates, skipping E2E or manual QA.

---

## 7. Definition of Done (whole plan)

- Every matrix row is `done` in the Status column, with its commit on `feature/app_implementation`.
- One `.\mvnw verify` on the final head passes all six layers with **0 skipped** tests; counts, duration and cost are recorded in the PR.
- `EvalIT` gates met (100 % HARD_RULE and INJECTION, ≥ 90 % STANDARD, no hard rule overridden); `docs/eval/threshold-selection.md` exists.
- Every AC-01…AC-59 maps to evidence (test, E2E id or QA screenshot) in the PR description; every TAC in the ADR set is met or explicitly waived by the human.
- Manual QA of all four screens on the real stack, screenshots compared with `assets/homepage.png` and the tokens.
- Independent Opus review and human `/code-review` findings resolved or recorded as accepted.
- One PR into `origin/main` opened at the human's request, reviewed and merged by the human.
- Then T34 deletes this plan and the briefs.

---

## 8. Contradictions and ambiguities (checked: plan × PRD × ADRs × AGENTS.md)

| ID | Finding | Effect on agents | Resolution / owner | Blocking? |
|---|---|---|---|---|
| A-01 | PRD AC-21 and §11.3 say Jev gets "only the compact case summary"; [D-08][A000§D08] sends the reduced photo too, and the ADR asks for a PRD update before implementation | Tests written from the PRD would contradict the ADR | T00 updates the PRD; H0 approves (decided 2026-12-04) | Yes, for T06/T07/T12 |
| A-02 | [A003§3.5] adds clarifications not in PRD §11.4: step 4b (*Dopytaj klienta*, unclear image), step 6 uses image fields, injection/model failure raise the next step in hard-rule cases | Same as A-01 | T00 adds them to PRD §11.4; H0 | Yes, for T07 |
| A-03 | PRD persona P2 says suspected user damage goes to human verification; [A003§3.5] step 5b gives J2 = tak → *Odrzucona* / *Propozycja gotowa* (step 4 forces review only when J2 is not confident); eval E24 accepts either | Implementer cannot know which is right | **Approved 2026-12-04:** keep the ADR rule; P2 reworded in T00 (commit `Docs: align PRD with ADR decisions`) | No (resolved) |
| A-04 | Root AGENTS.md describes the course project as TypeScript/Vercel AI SDK/React; `app/README.md` is a Next.js checklist; the ADRs choose Java/Spring + Angular | An agent may scaffold the wrong stack | Root AGENTS.md allows another stack via ADR; `app/AGENTS.md` is authoritative in `app/`. T00 replaces `app/README.md` with a pointer. Root AGENTS.md course text stays (trainer's) | No |
| A-05 | Root AGENTS.md says endpoint/database mocks must be derived from a fresh real capture; [A008§3.6]/TAC-02 forbid fixtures of model output | Unclear where captures go | §2 "Mocks and captures": no external endpoint is mocked; repository stubs come from real SQLite queries; LLM/Jev captures live only in briefs as documentation | No |
| A-06 | `app/AGENTS.md`: "use nothing else [than `.\mvnw verify`] as evidence"; TDD needs fast Red/Green runs of one test | Workers may think targeted runs are forbidden | **Approved 2026-12-04:** targeted runs allowed only as Red/Green feedback, never reported as verification (§2) | No (resolved) |
| A-07 | [A008§3.1] lists backend `verify` as step 6 after E2E; in a Maven reactor each module runs its whole lifecycle before the next, so backend IT/eval failures stop the build before the frontend | Misleading but harmless | Orchestrator fixes the table wording in T00 if the human agrees | No |
| A-08 | [A008§3.4] says P08 runs "as its own Playwright project with its own webServer"; `webServer` is a config-level option (to confirm in T01c), and the "restart with normal timeouts" step is unspecified | T21 cannot implement it as written | **Direction approved 2026-12-04:** a second config `playwright.failure.config.ts` run by a second exec execution inside `verify`; the P08 test restarts the backend jar itself with normal timeouts on the same temp DB. **Resolved 2026-12-04:** T01c showed that project-level `webServer` entries are *added* to top-level ones and that Windows ignores graceful shutdown, so the failure config's `webServer` starts only the frontend and a P08 fixture owns both backend launches. ADR-008 §3.4 amended | No (resolved) |
| A-09 | ADR §2 tables say Context7 was unavailable and IDs must not be invented; Context7 works now | Agents may skip Context7 | **Resolved 2026-12-04:** IDs recorded in [A000§2]; every ADR points there | No (resolved) |
| A-10 | `.gitignore` ignores `.agent-briefs/`; the plan commits briefs. `*.db` does not cover `copilot.db-wal`/`-shm`. (Also: `.claude` and `.agents` are ignored although a comment says skills are committed: outside this plan, reported only) | Briefs and WAL files mishandled | T00: `!docs/.agent-briefs/`, `app/backend/data/` (decided 2026-12-04) | No |
| A-11 | Q-008-1: nobody is assigned to label the photos and 8 HUMAN_IMAGE cases; if no photo shows "no user damage", POLICY cases cannot be evaluated | EvalIT cannot pass | H1b (human). Photo half can start after T02 | Yes, for T22b |
| A-12 | Q-008-2: p90 > 60 s with Jev image input — drop image or accept longer limit | Unknown until the first eval run | Decided in T23 by the human; any change is an ADR change | No (until T23) |
| A-13 | PRD flow 4.1 uses order `1234`; in the data it is a Velar Edge 18 (product 38, no card, 2024-12-21) → R6 *brak karty produktu* → *Wymaga weryfikacji*, not the happy path | E2E P01 would fail if it used 1234 | 1234 is illustrative; P01 and E13 use a real Nexon X15 order from 2025-10-01+ (40 exist) | No |
| A-14 | [A001§3.2] names one `CaseController`; the plan splits it into `CaseSubmissionController` (T15), `CaseQueryController` and `CaseDecisionController` (T14) so parallel workers own disjoint files | Reviewer may flag a deviation | Same endpoints and contracts; class split only. **Approved 2026-12-04** | No |
| A-15 | No root `.env`; the key comes from the process environment. Agents cannot read `.env` (deny rules) | Playwright `webServer` must inherit env | T21 brief: pass `process.env` through; never print the key | No |
| A-16 | `.claude/settings.json` runs an agent hook with web research on every `pom.xml` Edit/Write | Slow pom edits, extra tokens | Keep pom edits in T02 and orchestrator batches | No |
| A-17 | Full verify per commit costs about 8–15 min and ≤ USD 0.20 (ADR estimate) × ~35 commits | Time budget for the remaining course | **Approved 2026-12-04:** a wave of parallel rows is verified once on the combined tree, then committed row by row in dependency order | No |
| A-18 | TAC-005-01 wants `ng build` without warnings, and [A008§3.6] forbids skips, but Angular warnings and skipped tests do not fail builds by default | A green build could still have warnings/skips | **Resolved 2026-12-04 (T01b/T01c):** no runner fails on skips by itself. ADR-008 §8 amended: a verify-phase check of Surefire/Failsafe XML reports (T02 adds it, T05 extends it to Failsafe), Vitest `allowOnly: false` plus a skip-failing reporter (T17), Playwright `forbidOnly` plus a reporter (T21). `ng build` has no warnings-as-errors flag: budgets use error levels and T17 checks the build log for `WARNING` | No |
| A-20 | ADR-008 §3.2 said a system property registers the preflight listener; T01c: only `ServiceLoader` or `LauncherConfig` registers it | T05 would register nothing | **Resolved 2026-12-04:** ADR-008 §3.2 amended (service file + `app.preflight.enabled` gate, one Failsafe fork) | No (resolved) |
| A-21 | T01b: Vite proxy streaming of `text/event-stream` is undocumented; the Angular fetch `partialText` is cumulative and the documented option is `reportDownloadProgress` | SSE through `ng serve` may buffer | T18 starts with the proxy SSE spike (already in the row); the T17 brief uses `reportDownloadProgress` and slices the cumulative text | No |
| A-19 | Root AGENTS.md forbids browsing `course-materials/`; the PRD names `course-materials/exercise-data/{schema.sql,csv,kb}` as runtime data | Workers might refuse or over-read | Briefs allow exactly those paths, nothing else in `course-materials/` | No |
| A-22 | Found at T15 (2026-12-04): a case left `PROCESSING` by a killed JVM can never be retried (409), because the run guard is in memory | Manual QA restarts may strand a case | Follow-up before T21: a startup sweep marks `PROCESSING` cases `FAILED` with *Wymaga weryfikacji* (orchestrator, with a test) | No |
| A-23 | Found at T15: the Failsafe database `target/it-data/copilot.db` keeps every IT case between runs, so a customer's history (and Jev's history counts) grows run after run | EvalIT results drift between runs | T22b brief: EvalIT uses its own fresh database per run (unique path under `target/`), never a shared one | No (until T22b) |

---

## 9. Human review gates

| Gate | When | What the human decides |
|---|---|---|
| G0 | Passed 2026-12-04 | Approved this plan, A-03, A-06, A-08 (direction), A-14, A-17; authorized execution |
| H0 | After T00 | PRD diff |
| H1a | After T11 | Polish policies and prompts |
| H1b | Before T22b | Photo and HUMAN_IMAGE labels |
| T23 | After first green eval | Thresholds; Q-008-2 if latency is too high |
| G1 (T24) | End of Phase 1 | Phase 1 acceptance |
| T33 | End | Push, PR, review, merge |

<!-- Reference links -->
[PRD§1]: ../PRD.md#1-executive-summary
[PRD§3]: ../PRD.md#3-users--personas
[PRD§4]: ../PRD.md#4-main-flows
[PRD§6]: ../PRD.md#6-acceptance-criteria
[PRD§8]: ../PRD.md#8-constraints
[PRD§9.1]: ../PRD.md#91-new-case-form-nowa-sprawa
[PRD§9.2]: ../PRD.md#92-case-screen-sprawa-id
[PRD§9.3]: ../PRD.md#93-analytics-chat-analityka--phase-2
[PRD§9.4]: ../PRD.md#94-override-statistics-statystyki-zmian-decyzji--phase-3
[PRD§11.2]: ../PRD.md#112-rules
[PRD§11.3]: ../PRD.md#113-jev-input-and-judgments
[PRD§11.4]: ../PRD.md#114-decision-precedence-applied-by-code-first-match-wins
[PRD§11.5]: ../PRD.md#115-allowed-and-not-allowed
[PRD§11.6]: ../PRD.md#116-communication-of-decisions-first-message-polish
[PRD§11.7]: ../PRD.md#117-off-topic-and-out-of-scope-requests
[A000§2]: ../ADR/000-main-architecture.md#2-technology-documentation-references
[A000§repo]: ../ADR/000-main-architecture.md#repository-structure
[A000§4]: ../ADR/000-main-architecture.md#4-module-structure--dependencies
[A000§7]: ../ADR/000-main-architecture.md#7-environment-variables
[A000§9]: ../ADR/000-main-architecture.md#93-sequence-diagrams
[A000§D01]: ../ADR/000-main-architecture.md#d-01-monorepo-with-two-applications-and-a-maven-aggregator
[A000§D05]: ../ADR/000-main-architecture.md#d-05-jev-through-the-openrouter-decisions-api-pinned-to-typesafejev-113
[A000§D06]: ../ADR/000-main-architecture.md#d-06-reduced-jpeg-stored-as-a-blob-format-detected-by-magic-bytes
[A000§D08]: ../ADR/000-main-architecture.md#d-08-jev-receives-the-reduced-photo-together-with-the-text-summary
[A000§D09]: ../ADR/000-main-architecture.md#d-09-one-verification-command-every-model-call-in-tests-is-real
[A000§D10]: ../ADR/000-main-architecture.md#d-10-prompts-policies-and-the-known-issue-catalogue-are-versioned-resources
[A000§TAC]: ../ADR/000-main-architecture.md#technical-acceptance-criteria
[A001§3.1]: ../ADR/001-backend-api.md#31-initialisation-performed-once-by-the-implementing-agent
[A001§3.2]: ../ADR/001-backend-api.md#32-layers
[A001§3.3]: ../ADR/001-backend-api.md#33-case-state-machine
[A001§3.4]: ../ADR/001-backend-api.md#34-pipeline-execution-rules
[A001§3.5]: ../ADR/001-backend-api.md#35-configuration-properties
[A001§4]: ../ADR/001-backend-api.md#4-data-structures
[A001§5]: ../ADR/001-backend-api.md#5-interface-contracts
[A001§D1]: ../ADR/001-backend-api.md#d-001-1-the-pipeline-is-decoupled-from-the-http-stream
[A001§D2]: ../ADR/001-backend-api.md#d-001-2-validation-messages-are-produced-by-the-backend-and-mirrored-in-the-frontend
[A001§D3]: ../ADR/001-backend-api.md#d-001-3-magic-byte-detection-with-a-hand-written-signature-check
[A002§3.1]: ../ADR/002-llm-integration.md#31-clients
[A002§3.2]: ../ADR/002-llm-integration.md#32-stage-image--image-analysis
[A002§3.3]: ../ADR/002-llm-integration.md#33-stage-jev--typed-judgments
[A002§3.4]: ../ADR/002-llm-integration.md#34-stage-agent--proposal-message
[A002§3.5]: ../ADR/002-llm-integration.md#35-number-guard-ac-18
[A002§3.6]: ../ADR/002-llm-integration.md#36-conflict-and-injection-signals
[A002§3.7]: ../ADR/002-llm-integration.md#37-case-chat--streamed-with-read-only-tools
[A002§3.8]: ../ADR/002-llm-integration.md#38-jev-fallback-documented-not-implemented
[A002§D1]: ../ADR/002-llm-integration.md#d-002-1-structured-outputs-for-every-non-chat-llm-call
[A002§D2]: ../ADR/002-llm-integration.md#d-002-2-the-decision-labels-citations-quotes-and-closing-line-are-assembled-by-code
[A003§3.1]: ../ADR/003-decision-engine.md#31-date-arithmetic-ac-16-ac-17-ac-19
[A003§3.2]: ../ADR/003-decision-engine.md#32-rules
[A003§3.3]: ../ADR/003-decision-engine.md#33-known-issue-catalogue-known-issuesyaml
[A003§3.4]: ../ADR/003-decision-engine.md#34-thresholds-ac-23-ac-24
[A003§3.5]: ../ADR/003-decision-engine.md#35-decision-precedence-prd-114-first-match-wins
[A003§3.6]: ../ADR/003-decision-engine.md#36-policy-documents-prd-section-8-external-document-references
[A003§D1]: ../ADR/003-decision-engine.md#d-003-1-known-issues-are-a-curated-catalogue-with-verbatim-quotes
[A003§D2]: ../ADR/003-decision-engine.md#d-003-2-precedence-as-one-total-pure-function-with-reason-codes
[A004§3.1]: ../ADR/004-persistence.md#31-database-file-and-connection-pools
[A004§3.2]: ../ADR/004-persistence.md#32-migrations-flyway-classpathdbmigration
[A004§4]: ../ADR/004-persistence.md#4-data-structures
[A004§5]: ../ADR/004-persistence.md#5-interface-contracts
[A004§8]: ../ADR/004-persistence.md#8-testing-strategy
[A004§D1]: ../ADR/004-persistence.md#d-004-1-sample-data-imported-by-a-flyway-java-migration
[A004§D3]: ../ADR/004-persistence.md#d-004-3-separate-read-only-data-sources
[A005§3.1]: ../ADR/005-frontend.md#31-initialisation-performed-once-by-the-implementing-agent-powershell
[A005§3.2]: ../ADR/005-frontend.md#32-structure-and-routing
[A005§3.3]: ../ADR/005-frontend.md#33-state-handling
[A005§3.4]: ../ADR/005-frontend.md#34-forms
[A005§3.5]: ../ADR/005-frontend.md#35-streaming-client-sseclient-in-core
[A005§3.6]: ../ADR/005-frontend.md#36-screens
[A005§3.7]: ../ADR/005-frontend.md#37-theming-design-tokens--material-m3
[A005§8]: ../ADR/005-frontend.md#8-testing-strategy
[A005§D2]: ../ADR/005-frontend.md#d-005-2-httpclient-based-sse-parsing-for-all-streams
[A005§D3]: ../ADR/005-frontend.md#d-005-3-markdown-rendering-with-sanitisation
[A006§3.1]: ../ADR/006-analytics-chat.md#31-ambiguous-periods-ac-53
[A006§3.2]: ../ADR/006-analytics-chat.md#32-select-guard-ac-54
[A006§3.3]: ../ADR/006-analytics-chat.md#33-read-only-execution-ac-51-ac-55
[A006§3.4]: ../ADR/006-analytics-chat.md#34-agent-loop-per-user-turn
[A006§3.5]: ../ADR/006-analytics-chat.md#35-schema-description-given-to-the-agent
[A006§5]: ../ADR/006-analytics-chat.md#5-interface-contracts
[A006§D1]: ../ADR/006-analytics-chat.md#d-006-1-a-deterministic-guard-plus-a-database-level-read-only-connection
[A006§D2]: ../ADR/006-analytics-chat.md#d-006-2-the-date-arithmetic-for-periods-is-done-by-code
[A007§metrics]: ../ADR/007-override-statistics.md#metric-definitions
[A007§5]: ../ADR/007-override-statistics.md#5-interface-contracts
[A008§3.1]: ../ADR/008-testing-and-evaluation.md#31-the-single-command
[A008§3.2]: ../ADR/008-testing-and-evaluation.md#32-preflight
[A008§3.3]: ../ADR/008-testing-and-evaluation.md#33-evaluation-set-ac-45ac-47
[A008§3.4]: ../ADR/008-testing-and-evaluation.md#34-e2e-playwright-real-stack-nothing-mocked
[A008§3.5]: ../ADR/008-testing-and-evaluation.md#35-manual-qa-required-after-every-runtime-change-as-in-the-root-agentsmd
[A008§3.6]: ../ADR/008-testing-and-evaluation.md#36-forbidden-in-this-repository
[A008§8]: ../ADR/008-testing-and-evaluation.md#8-testing-strategy
[A008§9]: ../ADR/008-testing-and-evaluation.md#9-open-questions
[A008§D1]: ../ADR/008-testing-and-evaluation.md#d-008-1-evaluation-runs-inside-verify-not-as-a-separate-command
[A008§D3]: ../ADR/008-testing-and-evaluation.md#d-008-3-root-agentsmd-and-appagentsmd-carry-the-testing-rule
[DG]: ../design-guidelines.md
[AG-QA]: ../../AGENTS.md#manual-qa-required-after-every-task-that-affects-the-running-app
[AG-commit]: ../../AGENTS.md#commit-rules
