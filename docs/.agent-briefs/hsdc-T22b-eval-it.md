# Brief hsdc-T22b — EvalIT, report and gates

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T22b (and A-23) |
| Worker | Claude Code subagent, Sonnet 5.5 |
| Runs in parallel with | Nothing that touches `app/backend`. The orchestrator may read files. |
| Shell | Bash (Git Bash). Maven `./mvnw` inside `app/`. Repository root `d:\projects\jsystems-claude-code-2026-12`; absolute paths. |

## Goal and observable outcome
`EvalIT` (Failsafe, part of the normal `./mvnw -pl backend verify`) runs all 33 cases of `eval-cases.yaml` through the real application over HTTP, writes `app/backend/<build dir>/eval/eval-report.md` and `eval-report.json`, and then fails the build when a gate is missed (AC-45…AC-47, TAC-008-03).

## Specification (source of truth)
- `docs/ADR/008-testing-and-evaluation.md`: **§3.3** (case fields, labels, gating, report, sweep), §4 (EvalResult / EvalReport), §5 (`EvalIT` contract: `POST /api/cases` over HTTP on a random port, parallelism 4), §7 "Evaluation run", D-008-1.
- `docs/ADR/003-*.md`: precedence and thresholds, TAC-003-04 (no proposal contradicts a hard rule).
- `docs/PRD.md`: AC-45…AC-47.
- Plan risk **A-23**: EvalIT uses its **own fresh database per run** (unique path under the build directory), never the shared `target/it-data/copilot.db`.

## Existing code and data (committed — read, do not edit unless listed as editable)
- `app/backend/src/test/resources/eval/eval-cases.yaml` (33 cases, every `expected` filled; fields `id`, `title`, `businessDate` (null = default 2026-07-01), `form{…}`, `image`, `expected{decision,nextStep,reasonPl}`, `gate`, `labelSource`, `assumesNoUserDamage`) and `eval-image-labels.yaml` (5 photos, quoted string values). **Do not change any expected value or label.** They are the human-confirmed ground truth.
- `cases/submit/SubmitItSupport.java`: how the existing ITs start the full context on a random port, post the multipart form with a real photo from `assets/example-images/`, read SSE lines with the JDK `HttpClient`, and read the case afterwards. Reuse its approach (copy what you need into `eval/`; do not edit it).
- `config/AppProperties.java`: `businessDate` is an application property read at startup, not a request field. Five cases override it (`2026-06-22`, `2026-07-12`, `2026-07-17`, `2026-07-19`, `2026-08-05`), so you need one application context per distinct business date (6 in total), each with **its own fresh SQLite file**. Failsafe sets `app.db.path` as a JVM system property (`pom.xml`); your override must win over it (for example `@SpringBootTest(properties=…)` / `@DynamicPropertySource`, or command-line args to `SpringApplicationBuilder.run(...)`; plain `.properties(...)` defaults lose to system properties). Check the precedence in the Spring Boot 4.x docs through Context7 and prove it in the run (log the db path).
- `decision/DecisionPrecedence.java`, `ThresholdPolicy.java`, `PrecedenceInput.java`, `ReasonCode.java`: recompute the precedence for the threshold sweep from the run's own judgments.
- `cases/view/**`: `GET /api/cases/{id}` view with the decision, next step, reason code, judgments with probabilities. `stage_runs` rows have `latency_ms` and `cost_usd` per stage (cost may be null; report "n/a" then, never invent it).
- Preflight (`llm/preflight/**`) already runs once per Failsafe JVM.

## Design (fixed by ADR-008)
- Load and **validate before any model call**: every `HUMAN_IMAGE` case has `decision` and `nextStep` (else fail listing the ids); every photo label is set; every case with `assumesNoUserDamage: true` references a photo labelled `visibleUserDamage: "no"`; every `image` exists in `assets/example-images/`. Put this in a pure class with a unit test (`*Test`, Surefire).
- Run the cases over HTTP, parallelism 4 per context; wait for the SSE `done` (or `error`), then `GET /api/cases/{id}`. A pipeline failure counts as a disagreement and is reported with stage and code.
- Agreement per gate: `HARD_RULE` and `INJECTION` decision agreement 100 %; `STANDARD` ≥ 90 %; next-step agreement gated only for `HARD_RULE` and `INJECTION`, reported for all. Plus: no case whose actual proposal contradicts a hard rule (TAC-003-04: use the rule results of that case; check how the decision package defines it).
- Report (`eval-report.md` + `.json` under `${project.build.directory}/eval/`): per case expected vs actual decision and next step, reason code, judgments with probabilities, stage latencies, cost; error counts per reason category and per case type (`form.type` and `gate`); thresholds used; models used; totals; p50/p90 proposal latency and total cost; **threshold sweep** 0.60–0.95 step 0.05 per thresholded judgment, recomputed in-process from this run's judgments, agreement per gate for each combination (write the full sweep to JSON; in Markdown show the current thresholds row and the 10 best combinations that keep HARD_RULE and INJECTION at 100 %).
- Gate assertions run **after** the report is written, and the failure message names the failing gate and the case ids.
- Gate logic, agreement, the sweep and the report rendering are pure classes with unit tests; `EvalIT` only orchestrates.

## Steps (failing tests first)
1. Red (Surefire unit tests in `src/test/java/pl/course/copilot/eval/`): loader/validator (an unlabelled `HUMAN_IMAGE` case → failure listing its id; `assumesNoUserDamage` with a `"yes"` photo → failure; missing image file → failure), gate evaluator (a `HARD_RULE` disagreement → gate failure naming the case; `STANDARD` 29/33 vs 30/33 around the 90 % line with the exact rule ≥ 90 %; a hard-rule contradiction → failure), sweep (a small hand-built input where a threshold change flips one decision). Use small inline synthetic inputs in the unit tests, never model output. Record the Red output.
2. Implement. Green.
3. `EvalIT`. First run it alone during development: `./mvnw -B -pl backend verify -Dit.test=EvalIT -Dbuild.dir=target-t22b` (or the equivalent `-Dit.test` usage your Failsafe version supports; check `-Dbuild.dir` support in `pom.xml`). Then the final evidence is the **full** `./mvnw -B -pl backend verify -Dbuild.dir=target-t22b` (all unit tests and all ITs, no skips).
4. If a gate fails because the model disagrees: **do not change expected values, labels, gates, thresholds or prompts.** Finish, keep the report, and report the failing cases with their judgments and the reason code. That is a finding for the orchestrator and the human (T23), not something to tune away. Do not re-run the eval more than twice in total for the same code.

## Editable files
`app/backend/src/test/java/pl/course/copilot/eval/**` (new). Nothing else. If you need a change elsewhere (for example `pom.xml`, a main-code accessor, a test resource), stop and report the exact change with the reason.

## Forbidden
Git writes; editing other files (including both YAML files); mocks, stubs or recorded model output; skipped or disabled tests; `-DskipTests`/`-DskipITs`; lowering gates; reading `.env` or printing keys; querying the `complaints` table; putting photo content into any prompt or test input; deleting files; starting `ng serve` or the frontend; `cd` into `node_modules`.

## Handoff
Changed files; Red output; final unit and IT counts (Surefire and Failsafe, skipped = 0) and the BUILD line; the eval totals per gate, failing cases (id, expected, actual, reason code, judgments), p50/p90 latency, total cost, the run's wall time; the path to the report; the 3 best sweep combinations; anything in the ADR that was ambiguous and how you resolved it.
