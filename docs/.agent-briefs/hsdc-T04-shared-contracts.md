# Brief hsdc-T04 — Shared contracts and `GET /api/config`

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T04 · GitHub issue #9 |
| Worker | Claude Code subagent, Sonnet 5.5; reviewed line by line by the orchestrator (contract owner) |
| Runs in parallel with | **T03** (`persistence/**`, `sampledata/**`, `db/migration/**`, `application.yml`) and **T05** (`llm/**`). Do not touch their files. |
| Shell | Bash (Git Bash). Maven: `./mvnw` inside `app/`. Repository root `d:\projects\jsystems-claude-code-2026-12`; use absolute paths. |

## Goal and observable outcome
The frozen shared types of the backend exist in `pl.course.copilot.common`, every enum has its exact code and Polish label, `GET /api/config` returns the `ConfigResponse`, and errors are returned as RFC 9457 `ProblemDetail` (`application/problem+json`) with a Polish `detail`. After this task `common/**` is changed only by the orchestrator, so get the names right.

## Specification (source of truth — read these)
`docs/ADR/001-backend-api.md` §4 (all enums, ConfigResponse, error shape), §5 `GET /api/config`, layer table row `ApiExceptionHandler`; `docs/ADR/003-decision-engine.md` §4 (RuleResult, Proposal, AppliedThresholds), §3.5 reason codes; `docs/ADR/002-llm-integration.md` §3.2 (ImageDescription fields), §3.3 (judgments), §4 (Judgment), §5 error codes; `docs/PRD.md` AC-02, AC-03, AC-48, AC-49, §11.2 (rule names), §11.3 (judgments).

## Types to create (package `pl.course.copilot.common`; records and enums, immutable)
1. **Enums with `code()` = the constant name and `labelPl()`**:
   - `CaseType` RETURN "Zwrot", COMPLAINT "Reklamacja".
   - `ReasonCategory` (field `CaseType type`, `String sampleValue`, `labelPl`): CHANGED_MIND "Zmiana decyzji" `changed mind`; NOT_AS_EXPECTED "Nie spełnia oczekiwań" `does not meet expectations`; WRONG_ITEM_DELIVERED "Dostarczono niewłaściwy produkt" `wrong item delivered`; BATTERY_ISSUE "Problem z baterią" `battery issue`; CONNECTIVITY_ISSUES "Problemy z łącznością" `connectivity issues`; DAMAGED_IN_TRANSPORT "Uszkodzenie w transporcie" `damaged in transport`; MANUFACTURING_DEFECT "Wada fabryczna" `manufacturing defect`; PERFORMANCE_ISSUES "Problemy z wydajnością" `performance issues`; SCREEN_DEFECT "Wada ekranu" `screen defect`. Static `fromSampleValue(String)` and `forType(CaseType)` (in the order above).
   - `EquipmentCategory` (field `sampleValue` = the value in `products.category`): LAPTOP `laptop` "laptop", MONITOR `monitor` "monitor", ROUTER `router` "router", SMARTPHONE `smartphone` "smartfon", SMARTWATCH `smartwatch` "smartwatch", TABLET `tablet` "tablet", HEADPHONES `headphones` "słuchawki". (Values verified in `products.csv`: headphones, laptop, monitor, router, smartphone, smartwatch, tablet.) Static `fromSampleValue`.
   - `Decision` ACCEPTED "Uznana", REJECTED "Odrzucona", PARTIAL_REFUND "Częściowy zwrot".
   - `NextStep` READY "Propozycja gotowa", NEEDS_REVIEW "Wymaga weryfikacji", ASK_CUSTOMER "Dopytaj klienta"; plus `int strictness()` (READY 0 < ASK_CUSTOMER 1 < NEEDS_REVIEW 2, ADR-003 §3.5 "stricter").
   - `DecisionSource` AI "AI", HUMAN "Konsultant".
   - `Stage` IMAGE "Analiza zdjęcia", RULES "Reguły", JEV "Model decyzyjny", AGENT "Propozycja agenta" (in this order).
   - `StageStatus` STARTED, COMPLETED, FAILED. `CaseStatus` PROCESSING, AWAITING_DECISION, FAILED, CLOSED. `OrderVerification` VERIFIED, NOT_FOUND, NOT_PROVIDED. `HistorySource` HISTORICAL, APP_CASE. `ImageFormat` JPEG, PNG, WEBP.
   - `RuleId` R1…R7 with the Polish names from PRD §11.2 ("Zamówienie istnieje", "Status zamówienia", "Dni od zakupu", "Okno zwrotu (14 dni)", "Gwarancja (24 mies.)", "Znany problem z karty", "Kategoria po stronie sklepu").
   - `RuleOutcome`: SPELNIONA "spełniona", NIESPELNIONA "niespełniona", NIE_DOTYCZY "nie dotyczy", BRAK_DANYCH "brak danych", KWALIFIKUJE_SIE "kwalifikuje się", NIE_KWALIFIKUJE_SIE "nie kwalifikuje się", BRAK_ZNANEGO_PROBLEMU "brak znanego problemu", BRAK_KARTY_PRODUKTU "brak karty produktu". (R3 is always SPELNIONA per ADR-003 §3.2; there is no extra outcome.)
   - `JudgmentId` J1…J4 with `labelPl`: write short Polish labels faithful to PRD §11.3 (e.g. J1 "Zgodność ze znanym problemem", J2 "Uszkodzenie przez użytkownika", J3 "Rekomendowana decyzja", J4 "Następny krok"); report your choice.
   - `ErrorCode`: VALIDATION_FAILED, NOT_FOUND, CONFLICT, MODEL_TIMEOUT, MODEL_HTTP_ERROR (with the HTTP status carried separately; ADR text writes `MODEL_HTTP_<status>`), MODEL_INVALID_OUTPUT, JEV_INVALID_ANSWER, JEV_REFUSAL, NUMBER_MISMATCH, CLIENT_ABORTED, INTERNAL.
2. **Records**: `RuleResult(RuleId id, String namePl, RuleOutcome result, LinkedHashMap/SequencedMap<String,String> inputs, String explanationPl)`; `Judgment(JudgmentId id, String labelPl, String value, double probability, double threshold, boolean lowConfidence, boolean applicable)`; `AppliedThresholds(double j1, double j2, double j3, double j4, Instant capturedAt)`; `Proposal(Decision decision /*nullable*/, NextStep nextStep, String reasonCode, String reasonLinePl, boolean decidedByHardRule, List<JudgmentId> judgmentsUsed, List<JudgmentId> lowConfidence, boolean j3Conflict, boolean agentConflict, boolean injectionDetected)` with a `withAgentConflict()`-style copy method; `ImageDescription` with the fields of ADR-002 §3.2 (both-scenario fields required, return-only and complaint-only fields nullable; nested enums `ImageQuality` OK/UNCLEAR/NOT_A_DEVICE, `SignsOfUse` NONE/MINOR/CLEAR, `Tristate` YES/NO/UNKNOWN, `Cause` USER_MECHANICAL/USER_LIQUID/DEFECT/UNKNOWN, record `PlausibleCause(Cause cause, String explanationPl)`).
3. **Labels** helper `PolishLabels` if useful; no duplicated strings — the enum owns the label.
4. **Errors**: `ApiException` (status, `ErrorCode`, Polish detail, optional `Map<String,String> fieldErrors`) and `ApiExceptionHandler` (`@RestControllerAdvice`) producing `ProblemDetail` with `detail` in Polish, property `code` and, for validation, property `fieldErrors` (field → Polish message). Also map Spring's `MethodArgumentTypeMismatchException`/`HttpMessageNotReadableException` to 400 with Polish detail "Nieprawidłowe dane żądania", and anything unexpected to 500 "Wystąpił nieoczekiwany błąd" (no stack trace in the body).
5. **Config endpoint** in `pl.course.copilot.config`: `ConfigResponse` (record per ADR-001 §4: `businessDate`, `features{phase2,phase3}`, `limits{descriptionMinComplaint, descriptionMax, chatMessageMax, imageMaxBytes, allowedFormats}`, `equipmentCategories[{code,label}]`, `reasonCategories{RETURN:[…], COMPLAINT:[…]}`, `stageLabels`, `decisionLabels`, `nextStepLabels`) and `ConfigController` `GET /api/config`, reading `AppProperties` (do not change `AppProperties`; read it to see its accessors).

## Steps (failing tests first)
1. Unit tests (Surefire, no network, no DB): `ConfigControllerTest` with `@WebMvcTest(ConfigController.class)` + `@AutoConfigureMockMvc` (Boot 4: import from the Boot 4 test packages; `@MockitoBean` if you mock anything) asserting the JSON: business date `2026-07-01`; exactly 7 equipment categories in the AC-02 order "laptop, monitor, router, smartfon, smartwatch, tablet, słuchawki"; reason lists per type exactly as AC-03 (order and labels); stage, decision and next-step labels. `ReasonCategoryMappingTest`: every sample value round-trips; unknown → exception. `ApiExceptionHandlerTest`: a 404 `ApiException` gives `application/problem+json`, status 404, Polish `detail`, `code`; validation gives `fieldErrors`. `NextStepTest` for strictness order.
2. Run and record the Red failure (types missing). Implement. `./mvnw verify` green; record counts.
3. Startup: `./mvnw -pl backend spring-boot:run` (set `APP_DB_PATH` to a temp file outside the repo), then `curl -s localhost:8080/api/config` and keep the JSON for the Handoff; stop the process. If T03 is not merged yet and the app cannot start, run the controller test only and say so.

## Editable files
`app/backend/src/main/java/pl/course/copilot/common/**`, `app/backend/src/main/java/pl/course/copilot/config/ConfigController.java`, `.../config/ConfigResponse.java`, tests under `app/backend/src/test/java/pl/course/copilot/{common,config}/**` (not `AppPropertiesTest`). Nothing else — not `AppProperties`, not `application.yml`, not `pom.xml`.

## Forbidden
Git writes; skipped tests; network in Surefire tests; mocks of LLM/Jev; editing T03/T05 files; printing env values; reading `course-materials/` (the category values are given above).

## Handoff (final message)
Changed files; the Red output; final `./mvnw verify` counts; `GET /api/config` JSON (or why not); every naming choice you made beyond this brief (e.g. JudgmentId labels); contradictions found.

## Parallel-run rules (added by the orchestrator before dispatch)
- Two other workers build the same module at the same time. **Every** Maven command you run must use your own build folder: `./mvnw -pl backend -Dbuild.dir=target-t04 ...` (for example `./mvnw -pl backend -Dbuild.dir=target-t04 verify`). Never build into `target/`; it belongs to the orchestrator's evidence run.
- Do **not** start the application (no `spring-boot:run`, no `java -jar`): port 8080 is shared. Replace the startup step with "not run — orchestrator runs it" in your Handoff. Startup and the evidence `verify` are done by the orchestrator on the combined tree (plan decision A-17).
- Your `verify` with `-Dbuild.dir` is Red/Green feedback only (plan decision A-06), but it must be green before you hand back.
- Do not delete files (deletion is blocked in this environment). If a file should go away, list it in the Handoff.
