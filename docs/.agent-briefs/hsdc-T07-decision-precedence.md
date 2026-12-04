# Brief hsdc-T07 — Decision precedence and thresholds

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T07 · GitHub issue #12 |
| Worker | Claude Code subagent, Sonnet 5.5. **Mandatory independent Opus review** follows (AC-46's 100% gate depends on this function). |
| Runs in parallel with | T06 (`rules/**`), T08 (`imaging/**`), T09 (`llm/guard/**`), T10, T11, T14, T17. Touch only your files. |
| Shell | Bash (Git Bash). Maven: `./mvnw` inside `app/`. Repository root `d:\projects\jsystems-claude-code-2026-12`; absolute paths. |

## Goal and observable outcome
`DecisionPrecedence.decide(...)` is one **total, pure** function that reproduces every row of the ADR-003 §3.5 table, including the "Evaluation order and how to read the table" and the clarifications, and returns a `Proposal` with a reason code for every outcome. Hard-rule decisions (steps 1–2) can never be changed by judgments, the agent or the injection flag. `applyAgentReading` implements step 8.

## Specification (source of truth — read it fully, it is precise)
`docs/ADR/003-decision-engine.md` §3 component table (`ThresholdPolicy`, `DecisionPrecedence`), §3.4, **§3.5 entire section**, §4 Proposal, §5, D-003-2, §8 rows "Precedence table", "Hard rule versus Jev", "Missing Jev", "History ignored", TAC-003-02, TAC-003-03, TAC-003-04. `docs/PRD.md` §11.4 (updated 2026-12-04 with the clarifications), AC-23…AC-25. ADR-002 §3.3 "Answer mapping" (how J1–J4 values look).

## Shared types (from T04, `pl.course.copilot.common`, frozen — read, do not edit)
`RuleResult`, `RuleId`, `RuleOutcome`, `Judgment`, `JudgmentId`, `ImageDescription` (+ nested `ImageQuality`, `SignsOfUse`, `Tristate`), `Proposal`, `Decision`, `NextStep` (with `strictness()`), `CaseType`, `ReasonCategory`, `AppliedThresholds`. Missing something → stop and report.

## Design (fixed)
- Package `pl.course.copilot.decision`: `ThresholdPolicy` (from four thresholds; `isLow(judgment)` = probability < threshold; equality passes), `PrecedenceInput` record (caseType, reasonCategory, `List<RuleResult>` rules, `Optional`/nullable judgments (4 or none), nullable `ImageDescription`, `ThresholdPolicy`, boolean injectionDetected, boolean modelStageFailed), `DecisionPrecedence` with `Proposal decide(PrecedenceInput)` and `Proposal applyAgentReading(Proposal, boolean agrees)`, and `ReasonCode` enum listing **every** code the function can return (e.g. `STEP1_CANCELLED`, `STEP2A_…`, `STEP2B_…`, `STEP3_SELLER_FAULT`, `STEP3_NO_ORDER`, `STEP3_PENDING`, `STEP3_NOT_QUALIFYING_MATCH`, `STEP3_MODEL_FAILED`, `STEP3_INJECTION`, `STEP3_PARTIAL_REFUND`, `STEP4_LOW_CONFIDENCE`, `STEP4B_ASK_CUSTOMER`, `STEP5A_KNOWN_ISSUE`, `STEP5B_USER_DAMAGE`, `STEP5C_SERVICE_DIAGNOSIS`, `STEP6A_…`, `STEP6B_…`, `STEP6C_…`, `STEP7_JEV`, `STEP7C_CONFLICT`, `STEP8_AGENT_CONFLICT`, `NO_PROPOSAL_MODEL_FAILED` — name them consistently; `Proposal.reasonCode` stores `ReasonCode.name()`), each with a Polish reason line (`reasonLinePl`, shown next to the badge, PRD §9.2; short, factual, no numbers that are not in the rule results).
- Judgment value mapping: J1/J2 values `TAK`/`NIE`; J3 value a `Decision` code; J4 a `NextStep` code (ADR-002 §4).
- "Judgments used" follow the table's last column; only used judgments can trigger step 4. `Proposal.lowConfidence` lists the used ones below threshold.
- Pure: no Spring Web/JDBC/`llm` imports, no system clock (TAC-003-03), no customer history parameter at all ("History ignored" is proven by the signature plus a test that builds two inputs differing only in data that is not a parameter — document how).
- Decision **none** (null) only when the JEV stage failed and no hard rule decided; the reason line is then "Brak propozycji — decyzję podejmuje konsultant".

## Steps (failing tests first)
1. `DecisionPrecedenceTest` — table-driven (`@ParameterizedTest` with a `@MethodSource` of named rows): at least one row per step 1, 2a, 2b, each step-3 trigger, 4, 4b (J4 confident and `imageQuality` ≠ OK), 5a, 5b, 5c, 6a, 6b, 6c, 7, 7c, 8; plus the hard-rule next-step rule (injection / model failure / agent disagreement raise the next step but keep the decision); threshold equality → not low. Expected decision, next step and reason code per row, derived **only from the ADR table**. `HardRuleInvarianceTest` (TAC-003-04): for every steps-1–2 input, iterate all J1–J4 value/probability combinations from a small grid, both flags and both agent readings → decision unchanged. `ReasonCodeCoverageTest` (TAC-003-02): every `ReasonCode` value appears in at least one table row. `MissingJevTest`. `NoSystemClockTest` for `decision`.
2. Record the Red failure. Implement. Green.
3. Controlled mutation: swap the order of steps 4 and 5 (or make equality count as low) → at least one row fails; revert.
4. `./mvnw verify` green; record counts.

## Editable files
`app/backend/src/main/java/pl/course/copilot/decision/**`, `app/backend/src/test/java/pl/course/copilot/decision/**`.

## Forbidden
Git writes; editing `common/**`, `rules/**`, `application.yml`, `pom.xml`; skipped tests; network; deriving expectations from `complaints.decision` or any historical data.

## Handoff
Changed files; Red output; mutation output; `./mvnw verify` counts + BUILD line; the full list of reason codes with their Polish lines; every place where the ADR table was ambiguous and how you read it (the reviewer will check these).

## Parallel-run rules (added by the orchestrator before dispatch)
- Other workers build the same module at the same time. **Every** Maven command must use your own build folder: `./mvnw -pl backend -Dbuild.dir=target-t07 ...` from `app/`. Never build into `target/`.
- Do not start the application; the orchestrator does startup and the evidence `verify` on the combined tree (plan decisions A-06, A-17). Your `verify` must still be green before you hand back.
- Do not delete files (blocked in this environment); list unwanted files in the Handoff.
