# Brief hsdc-T12 — Stages IMAGE and JEV

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T12 |
| Worker | Claude Code subagent, Sonnet 5.5 |
| Runs in parallel with | T13 (`llm/agent/**`) and possibly frontend workers. Touch only your files. |
| Shell | Bash (Git Bash). Maven: `./mvnw` inside `app/`. Repository root `d:\projects\jsystems-claude-code-2026-12`; absolute paths. |

## Goal and observable outcome
Two stage components that the pipeline (T15) will call:
- `ImageAnalyzer`: for a case type and the reduced JPEG, returns a validated `ImageDescription` from the real `IMAGE_MODEL`, regenerating once on invalid output, within the IMAGE timeout;
- `JevJudge`: for a compact case summary and the reduced JPEG, returns the four validated judgments J1–J4 with thresholds and low-confidence flags from the real Jev model, failing closed on any invalid answer.

## Specification (source of truth)
`docs/ADR/002-llm-integration.md` §3.1 (components), **§3.2**, **§3.3** (request, questions, answer mapping and validation), §4 (Judgment, ImageDescription), §5 (error codes), §8 rows for image and Jev, TAC-002-02, TAC-002-03, TAC-002-04, TAC-002-07. `docs/ADR/000-main-architecture.md` D-08. `docs/PRD.md` §11.3 (what Jev receives: no dates, no rule arithmetic), AC-13, AC-21, AC-22, AC-30. `assets/example-images/README.md` — **never tell a model what a photo shows; never put a photo's content into prompts or test inputs; never generate images.**

## Existing code (committed — read, do not edit)
- `pl.course.copilot.llm.client`: `OpenRouterChatClient.structured(role, systemPrompt, userParts, schemaClass, timeout, stage, caseId)` → `StructuredResult<T>`; `UserPart.text(..)` / image part (see `UserPart`); `JevClient.decide(JevRequest, deadline, stage, caseId)` → `JevResponse`; DTOs `JevRequest`, `JevAsset`, `JevQuestion.noul/choice`, `JevAnswer(type, noul, choice, confidence, probabilities)`; `LlmCallException` (string codes `LLM_HTTP_ERROR`, `LLM_CALL_FAILED`, `LLM_EMPTY_OUTPUT`, `JEV_HTTP_ERROR`, `JEV_CALL_FAILED`, `JEV_TIMEOUT`, plus the HTTP status). `ModelRole.IMAGE`.
- `pl.course.copilot.llm.prompt.PromptLibrary`: `template(PromptId.IMAGE_RETURN | IMAGE_COMPLAINT)` (no placeholders).
- `pl.course.copilot.imaging.NormalizedImage` (`jpeg()` bytes, width, height).
- `pl.course.copilot.common` (frozen): `ImageDescription` (+ `ImageQuality`, `SignsOfUse`, `Tristate`, `Cause`, `PlausibleCause`), `Judgment`, `JudgmentId` (labels), `AppliedThresholds`, `CaseType`, `ReasonCategory`, `RuleOutcome`, `Decision`, `NextStep`, `ErrorCode` (`MODEL_TIMEOUT`, `MODEL_HTTP_ERROR`, `MODEL_INVALID_OUTPUT`, `JEV_INVALID_ANSWER`, `JEV_REFUSAL`).
- `pl.course.copilot.sampledata.HistoryEntry` (for the history counts).
- `pl.course.copilot.config.AppProperties`: `timeouts().image()`, `timeouts().jev()`, `jev().model()`, `jev().thresholds()`.
- Real API shapes: `docs/.agent-briefs/hsdc-T05-openrouter-clients.md` "Handoff captures". The `choice` answer was not captured yet — step 1 does that.

## Design (fixed)
- `llm/StageFailure.java` (exception): `ErrorCode code`, `Integer httpStatus`, Polish-free technical `message`, optional `rawResponse` (for `stage_runs.raw_response_json`). Map `LlmCallException`: timeouts → `MODEL_TIMEOUT`; HTTP errors → `MODEL_HTTP_ERROR` with the status; empty/invalid structured output → `MODEL_INVALID_OUTPUT`; Jev validation → `JEV_INVALID_ANSWER`; Jev `refusal` → `JEV_REFUSAL`. T15 consumes it.
- `llm/image/`: two output schema records (return / complaint) exactly per ADR-002 §3.2 field lists, mapped to `ImageDescription`; `ImageAnalyzer.analyze(CaseType, byte[] jpeg, String caseId)` → `ImageResult(ImageDescription, model, latency, tokens, cost)`. The request is the system prompt from `PromptLibrary` + **one** user part, the image only (no text describing the case, category or model). Validation per §3.2; one regeneration if time remains; total deadline `timeouts().image()`.
- `llm/jev/`:
  - `JevCaseSummary` record: caseType, reasonCategory, customerDescription, `ImageDescription` (non-null: JEV runs only after IMAGE succeeded), R6 outcome + verbatim quote (nullable), history counts by type within the last 24 months before the business date (`HistoryCounts.from(List<HistoryEntry>, LocalDate businessDate)` — the cut-off is computed here by code, the counts go to Jev, never the dates).
  - `JevRequestBuilder.build(JevCaseSummary, byte[] jpeg, String caseId)` → `JevRequest`: Polish `state` array exactly per §3.3 (customer text clearly marked as customer-supplied); asset key `img-<uuid>` referenced exactly once in `state`; questions `j1_known_issue_match`, `j2_user_damage`, `j3_decision` (criteria `accepted`/`rejected`/`partial_refund`), `j4_next_step` (criteria `ready`/`needs_review`/`ask_customer`) with the English instructions from §3.3 (write the criteria texts from the policies, in English, ASCII keys); `session_id` = case id; no `user`. No dates, day counts or rule results anywhere in `state` (TAC-002-03).
  - `JevAnswerValidator.validate(Map<String, JevAnswer>, boolean j1Applicable, Thresholds)` → `List<Judgment>` in order J1–J4, or `StageFailure(JEV_INVALID_ANSWER | JEV_REFUSAL)`; mapping per §3.3 (TAK/NIE for J1/J2 at 0.5, probability `max(noul, 1 − noul)`; J3 → `Decision` code, J4 → `NextStep` code, probability `probabilities[choice]`); `lowConfidence = probability < threshold`; `applicable` false for J1 when R6 is neither `KWALIFIKUJE_SIE` nor `NIE_KWALIFIKUJE_SIE`.
  - `JevJudge.judge(JevCaseSummary, byte[] jpeg, String caseId)` → `JevResult(judgments, AppliedThresholds, rawAnswersJson, model, latency, usage)`; deadline `timeouts().jev()`.

## Steps (failing tests first)
1. **Capture first (AGENTS.md rule):** one real Decisions call with all four questions (two `noul`, two `choice` with criteria) on `phone-1.jpg` (reduced through `ImageNormalizer`) with a neutral synthetic state that says nothing about what the photo shows. Record status, headers (no Authorization/Set-Cookie) and the verbatim body in your Handoff. Build the validator's unit-test inputs from that shape (they are inputs to a pure validator, ADR-002 §8, not substitutes for the endpoint; never store model output as a test fixture file).
2. Red first — unit (Surefire, no network): `ImageRequestIsolationTest` (TAC-002-02: the built request for either scenario contains exactly one user part, the image, and no description/category/model-name text), `JevRequestTest` (TAC-002-03: no date pattern, no "dni", no rule ids or outcomes in `state`; asset key appears exactly once; four question keys; J1 instruction present even without a known issue), `JevAnswerValidatorTest` (missing key, refusal, wrong type, probability > 1, choice not in criteria, choice missing from probabilities → fail; boundary noul 0.5 → TAK; threshold equality → not low; J1 not applicable flag), `HistoryCountsTest`.
3. Red first — integration (Failsafe, real endpoints, nothing mocked): `ImageAnalyzerIT` — each of the 5 photos in `assets/example-images/` × both scenarios: valid `ImageDescription`, non-empty Polish `descriptionPl`, enums valid, scenario-specific fields present (assert structure only, never what the photo shows). `JevJudgeIT` — the contract per photo (4 valid judgments) and once with a summary whose image part is omitted (request still valid per ADR-002 §8). Keep the IT count modest (cost); reuse one Spring-free setup through `TestAppProperties`.
4. Record the Red output. Implement. Green.
5. `./mvnw -pl backend -Dbuild.dir=target-t12 verify` from `app/` green; record counts and the cost line from the model-call logs.

## Editable files
`app/backend/src/main/java/pl/course/copilot/llm/StageFailure.java`, `.../llm/image/**`, `.../llm/jev/**`, and `app/backend/src/test/java/pl/course/copilot/llm/{image,jev}/**`.

## Forbidden
Git writes; editing `common/**`, `llm/client/**`, `llm/prompt/**`, prompts/policies resources, `application.yml`, `pom.xml`; mocking, stubbing or recording any LLM/Jev response in a test; skipped tests; reading `.env`; telling a model what a photo shows; generating or editing images; starting the app.

## Parallel-run rules
Always `-Dbuild.dir=target-t12`; never start the app; never delete files; no git writes. If the shared tree does not compile because of another worker's unfinished files, wait and retry, or verify in an isolated copy (`git archive HEAD` into the scratchpad + your files) and say so.

## Handoff
Changed files; the capture from step 1 (verbatim); Red output; final Surefire/Failsafe counts + BUILD line; the per-photo IT summary (status only, no photo descriptions); the J3/J4 criteria texts you wrote; the error-code mapping table; contradictions.
