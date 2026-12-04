# ADR-001: Backend Application, API Contracts and Case Pipeline

**Date:** 2026-12-03
**Status:** Accepted
**Relates to:** [`000-main-architecture.md`](000-main-architecture.md)

---

## 1. Scope

Covers the Spring Boot application: initialisation, package layout, configuration, REST and SSE contracts, request validation, the case pipeline (stages, persistence after each stage, retry), the final decision and error handling.

Not covered here: LLM and Jev calls and prompts ([002](002-llm-integration.md)), rule and precedence logic ([003](003-decision-engine.md)), table design ([004](004-persistence.md)), Phase 2/3 endpoints ([006](006-analytics-chat.md), [007](007-override-statistics.md)).

---

## 2. Technology Documentation References

| Library | Context7 ID or official docs | Used for |
|---|---|---|
| Spring Boot 4.2.0 | https://docs.spring.io/spring-boot/reference/ · https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide | Application, configuration, `.env` import |
| Spring Boot task execution (virtual threads) | https://docs.spring.io/spring-boot/reference/features/task-execution-and-scheduling.html | Virtual-thread executor |
| Spring Boot external config | https://docs.spring.io/spring-boot/reference/features/external-config.html | `spring.config.import` with extension hint |
| Spring MVC async / SSE (Framework 7.1.0) | https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-ann-async.html | `SseEmitter` |
| Spring Initializr | https://start.spring.io (metadata API) | Project generation |
| TwelveMonkeys ImageIO 3.15.3 | https://github.com/haraldk/TwelveMonkeys | WebP and JPEG decoding |

Context7 IDs: see [000 Section 2](000-main-architecture.md#2-technology-documentation-references) (resolved 2026-12-04).

---

## 3. Component Design

### 3.1 Initialisation (performed once by the implementing agent)

1. In PowerShell from the repository root, download the Initializr project for Spring Boot **4.2.0**, Java **25**, Maven, packaging jar, artifactId `backend`, with the dependencies `web`, `validation`, `jdbc`, `flyway`, `sqlite`, `actuator`, `configuration-processor`, `spring-restclient`. Use `curl.exe` against `https://start.spring.io/starter.zip` with those query parameters, then `Expand-Archive` into `app/backend`.
2. Move `mvnw`, `mvnw.cmd` and `.mvn/` from `app/backend` to `app/`. Create the aggregator `app/pom.xml` (packaging `pom`, modules `backend`, `frontend`, `e2e`). Check the generated starters: `spring-boot-starter-webmvc`, `-jdbc`, `-flyway`, `-validation`, `-actuator`, `-restclient`, the matching `-test` starters, and `sqlite-jdbc` with runtime scope.
3. Add `com.openai:openai-java:4.117.0`, `com.twelvemonkeys.imageio:imageio-webp:3.15.3` and `imageio-jpeg:3.15.3`. Add `maven-failsafe-plugin` for `*IT` classes. Do not add `openai-java-spring-boot-starter`: it targets Boot 2.7 and is end-of-life.
4. Confirm with `.\mvnw -v` and a first `.\mvnw verify` that the empty application compiles and starts. Record compilation, test and startup as separate checks.

Boot 4 specifics to respect:
- use `@MockitoBean`, not the removed `@MockBean`;
- add `@AutoConfigureMockMvc` explicitly;
- Jackson 3 lives in the `tools.jackson` packages;
- use `RestTestClient` or the JDK `HttpClient` instead of `TestRestTemplate`.

### 3.2 Layers

| Component | Responsibility |
|---|---|
| `ConfigController` | Serves `GET /api/config` |
| `OrderController` → `OrderLookupService` | Order lookup with items, customer country, history |
| `CaseController` | `POST /api/cases`, `GET /api/cases/{id}`, image, retry, decision |
| `CaseSubmissionValidator` | Field and image validation with the Polish messages from the PRD |
| `CasePipeline` | Runs the stages IMAGE → RULES → JEV → AGENT from a given start stage; persists after each stage; publishes stage events to a `StageEventSink` |
| `StageEventSink` | Abstraction over `SseEmitter`: sends events, sends heartbeats, ignores a disconnected client without stopping the pipeline |
| `CaseRepository`, `StageRunRepository`, `ChatMessageRepository`, `CaseImageRepository` | `JdbcClient`-based persistence |
| `FinalDecisionService` | Validates and stores confirm or manual decisions |
| `ChatController` → `CaseChatService` | Chat endpoint (logic in 002) |
| `ApiExceptionHandler` | Maps exceptions to `ProblemDetail` with Polish `detail` |

### 3.3 Case state machine

States: `PROCESSING` → `AWAITING_DECISION` | `FAILED` → `CLOSED`.
- `PROCESSING`: stages are running.
- `FAILED`: a model stage failed. Rule results are present (rules never call a model), the next step is forced to *Wymaga weryfikacji*, and the manual decision form and *Spróbuj ponownie* are both available.
- `AWAITING_DECISION`: all stages completed.
- `CLOSED`: the final decision is saved. No further decision changes are possible; the chat remains available (AC-41).

A retry is allowed only in `FAILED`. A decision is allowed in `AWAITING_DECISION` and `FAILED`. A *Zatwierdź decyzję* confirmation is allowed only in `AWAITING_DECISION` with next step *Propozycja gotowa* (AC-38).

### 3.4 Pipeline execution rules

- The POST request is validated synchronously. A validation failure returns `400` JSON before any stream starts.
- After validation, the controller does the following:
  1. inserts the case and the reduced image in one transaction;
  2. returns an `SseEmitter` with a timeout of 180 s;
  3. sends `case` as the first event;
  4. starts the pipeline on the virtual-thread task executor.
- **The pipeline runs to completion even if the client disconnects.** The case is saved in every outcome, so the agent can open `/sprawa/{id}` later.
- Each stage writes a `StageRun` row: start, end, status, model id, latency, error. Its outputs are saved before the next stage starts, so the retry can resume from the failed stage (AC-44).
- RULES is deterministic and never calls a model. If an unexpected exception occurs in RULES, the case is saved as `FAILED` with stage RULES.
- Retry: `POST /api/cases/{id}/retry` finds the earliest failed stage in the latest attempt and reruns that stage and every later stage. Outputs of earlier successful stages are reused as stored. Rule results are recomputed only if RULES itself failed.
- A heartbeat comment event is sent every 10 s while a stream is open, so that a disconnect is detected.
- Concurrency: one pipeline per case at a time. A second retry on a case in `PROCESSING` returns `409`.

### 3.5 Configuration properties

Bound to validated `@ConfigurationProperties` records with the prefix `app`:

| Property | Default | Notes |
|---|---|---|
| `app.business-date` | `2026-07-01` | Env `APP_BUSINESS_DATE`; ISO date |
| `app.limits.description-min-complaint` | 10 | AC-10 |
| `app.limits.description-max` | 2000 | AC-10 |
| `app.limits.chat-message-max` | 2000 | AC-36 |
| `app.limits.image-max-bytes` | 10485760 | AC-12 (10 MB = 10 × 1024 × 1024 bytes) |
| `app.limits.history-entries` | 5 | AC-08 |
| `app.image.max-edge-px` | 1568 | D-06 |
| `app.image.jpeg-quality` | 0.85 | D-06 |
| `app.jev.model` | `typesafe/jev-1.13` | Env `JEV_MODEL` |
| `app.jev.thresholds.j1` … `j4` | 0.80 each | AC-23; selected values documented in `docs/eval/` |
| `app.timeouts.image` / `jev` / `agent` | 20 s / 15 s / 25 s | Per stage, including the single retry |
| `app.timeouts.chat-first-token` | 5 s | Logged when exceeded (AC-33); not a hard abort |
| `app.timeouts.chat-total` | 60 s | Hard abort of a chat reply |
| `app.models.image` / `agent` / `analytics` | `${LLM_MODEL}` | Env `IMAGE_MODEL`, `AGENT_MODEL`, `ANALYTICS_MODEL` |
| `app.openrouter.base-url` / `decisions-url` / `api-key` | see 000 Section 7 | The key is never logged |
| `app.analytics.row-limit` / `query-timeout` / `max-corrections` | 200 / 5 s / 2 | Phase 2 |
| `app.features.phase2` / `phase3` | false / false | Hide navigation and return 404 for disabled APIs |
| `app.db.path` / `app.sample-data.dir` | see 000 Section 7 | |

Spring settings:
- `spring.threads.virtual.enabled=true`
- `spring.servlet.multipart.max-file-size=10MB` and `max-request-size=11MB`. Boot's default file limit of 1 MB must be raised. The 10 MB limit is also checked in code, so that the Polish message can be returned.
- `spring.config.import=optional:file:../../.env[.properties]`
- `spring.http.clients.imperative.factory=jdk`

---

## 4. Data Structures

Conceptual DTOs. Field names are camelCase in JSON. Enums are serialised as UPPER_SNAKE codes; the frontend maps them to Polish labels from `GET /api/config`.

**Enums**
- `CaseType`: `RETURN`, `COMPLAINT`
- `ReasonCategory`:
  - RETURN: `CHANGED_MIND`, `NOT_AS_EXPECTED`, `WRONG_ITEM_DELIVERED`
  - COMPLAINT: `BATTERY_ISSUE`, `CONNECTIVITY_ISSUES`, `DAMAGED_IN_TRANSPORT`, `MANUFACTURING_DEFECT`, `PERFORMANCE_ISSUES`, `SCREEN_DEFECT`
  - Mapping to the sample data: `changed mind`, `does not meet expectations`, `wrong item delivered`, `battery issue`, `connectivity issues`, `damaged in transport`, `manufacturing defect`, `performance issues`, `screen defect`.
- `EquipmentCategory`: `LAPTOP`, `MONITOR`, `ROUTER`, `SMARTPHONE`, `SMARTWATCH`, `TABLET`, `HEADPHONES`. These map to the sample `category` values; the Polish labels are laptop, monitor, router, smartfon, smartwatch, tablet, słuchawki (AC-02).
- `Decision`: `ACCEPTED` (Uznana), `REJECTED` (Odrzucona), `PARTIAL_REFUND` (Częściowy zwrot)
- `NextStep`: `READY` (Propozycja gotowa), `NEEDS_REVIEW` (Wymaga weryfikacji), `ASK_CUSTOMER` (Dopytaj klienta)
- `DecisionSource`: `AI`, `HUMAN`
- `Stage`: `IMAGE` (Analiza zdjęcia), `RULES` (Reguły), `JEV` (Model decyzyjny), `AGENT` (Propozycja agenta)
- `OrderVerification`: `VERIFIED`, `NOT_FOUND`, `NOT_PROVIDED`

**ConfigResponse:** `businessDate`; `features` {phase2, phase3}; `limits` (description min/max, chat max, image max bytes, allowed formats); `equipmentCategories` [{code, label}]; `reasonCategories` per case type [{code, label}]; `stageLabels`; `decisionLabels`; `nextStepLabels`.

**OrderLookupResponse:**
- `orderNumber`, `orderDate`, `status` (`completed` | `cancelled` | `pending`), `customerCountry`
- `items` [{itemId, productId, productName, equipmentCategory, unitPrice}]
- `history`: {`entries` [{date, productName, type, decision, source: `HISTORICAL` | `APP_CASE`}], up to 5 most recent; `remainingCount`}

The customer's name is not returned. The frontend does not need it, which follows the data-minimisation principle.

**CaseSubmission** (multipart part `case`, JSON):
- `type`, `orderNumber` (optional), `orderItemId` (required when the order exists and has 2–3 items)
- `equipmentCategory`, `modelName`, `purchaseDate`, `reasonCategory`, `description`, `continueWithoutOrder` (boolean)

The second part, `image`, is the file.

**CaseView** (`GET /api/cases/{id}`):
- **Identity and form:** `id`, `status`, `type`, `reasonCategory`, `form` (as submitted)
- **Order:** `orderVerification`, `order` (order summary as above, or null), `differences` [{field, formValue, orderValue}]
- **Image:** `imageDescription` {text, signsOfUse, resellable (return), damageType, plausibleCauses (complaint)}, `imageUrl`
- **Rules and Jev:** `rules` [{id, name, result, inputs map, explanation}], `judgments` [{id, label, value, probability, threshold, lowConfidence, applicable}], `appliedThresholds`
- **Proposal:** `proposal` {decision, nextStep, reasonLine, decidedByHardRule, conflict {present, aiSide, otherSide}, injectionDetected}
- **Progress:** `stages` [{stage, status, attempt, error}], `failedStage`
- **Chat:** `messages` [{id, role, kind, content, status, createdAt}]
- **Final decision:** `finalDecision` {decision, source, justification, differsFromProposal, decidedAt} or null
- **Timestamps:** `createdAt`, `updatedAt`

**DecisionRequest:** `action` (`CONFIRM` | `MANUAL`), `decision` (required for MANUAL), `justification` (required for MANUAL, 1–2000 characters).

**SSE event types** (`event:` name, `data:` JSON; one JSON object per event):

| Event | Data | Emitted by |
|---|---|---|
| `case` | {caseId} | Case submit (first event) |
| `stage` | {stage, status: `STARTED` \| `COMPLETED` \| `FAILED`, label, message?} | Submit and retry |
| `done` | {caseId, status, nextStep} | Submit and retry (last event) |
| `delta` | {text} | Chat |
| `tool` | {name, label} | Chat (Polish label, e.g. "Sprawdzam historię klienta") |
| `message` | {messageId, status} | Chat (last event) |
| `error` | {code, message (Polish)} | Any stream; followed by stream completion |

---

## 5. Interface Contracts

### `GET /api/config`
Returns `ConfigResponse`. Never fails, unless the configuration is invalid, which already fails at startup.

### `GET /api/orders/{orderNumber}`
- **Input:** a positive integer; anything else → `400` "Numer zamówienia musi być liczbą".
- **Output:** `200 OrderLookupResponse`, within 2 s (AC-04; local SQLite with indexes from 004).
- **Errors:** `404` with detail "Nie znaleziono zamówienia o numerze {n}" (AC-07).

### `POST /api/cases` (multipart/form-data → text/event-stream)
- **Validation** (all errors collected; `400` with `fieldErrors`; messages exactly as in the PRD):
  - type and reason category required; the reason category must belong to the type (AC-03);
  - purchase date not after the business date: "Data zakupu nie może być późniejsza niż {date}" (AC-09);
  - complaint description of at least 10 characters: "Opis jest wymagany dla reklamacji (min. 10 znaków)"; maximum 2000 characters for both types (AC-10);
  - image required: "Dodaj zdjęcie urządzenia"; exactly one file (AC-11);
  - signature not JPEG, PNG or WebP: "Dozwolone formaty: JPEG, PNG, WebP"; more than 10 MB: "Plik przekracza limit 10 MB" (AC-12);
  - the image cannot be decoded → "Nie udało się odczytać zdjęcia" (any ImageIO read warning, e.g. a truncated JPEG, counts as undecodable, because `ImageIO.read` returns a partial image without an exception; T08);
  - order exists with several items and no `orderItemId` → "Wybierz pozycję zamówienia" (AC-04).
- **Order handling:**
  - the order number is given and found → `VERIFIED`, and the differences against the selected item are computed (AC-06);
  - given but not found → `NOT_FOUND`;
  - absent → `NOT_PROVIDED`.

  For `VERIFIED`, rules use order data; otherwise they use form data (flow 4.7).
- **Output:** an SSE stream as described in Section 4.
- **Notes:** no authentication; the image bytes are read fully and normalised before the case row is committed, and before the emitter is returned. Spring defers multipart cleanup until an async request completes, but the pipeline must not depend on that.

**Messages not given by the PRD** (agreed 2026-12-04 at T10; field keys are the JSON names, plus `image`):

| Field | Message |
|---|---|
| `type` | Wybierz typ zgłoszenia |
| `reasonCategory` (missing) | Wybierz kategorię przyczyny |
| `reasonCategory` (not of the type, AC-03) | Kategoria przyczyny nie pasuje do typu zgłoszenia |
| `equipmentCategory` | Wybierz kategorię sprzętu |
| `modelName` | Podaj model urządzenia |
| `purchaseDate` (missing) | Podaj datę zakupu |
| `description` (over 2000 characters) | Opis może mieć maksymalnie 2000 znaków |
| `image` (more than one file) | Dodaj dokładnie jedno zdjęcie |

Decision, image and state messages (agreed 2026-12-04 at T14):

| Situation | Status | Message |
|---|---|---|
| MANUAL without a decision | 400 | Wybierz decyzję |
| Justification over 2000 characters | 400 | Uzasadnienie może mieć maksymalnie 2000 znaków |
| Missing or unknown `action` | 400 | Wybierz sposób zapisu decyzji |
| Decision while the case is `PROCESSING` | 409 | Sprawa jest w trakcie przetwarzania |
| CONFIRM when the proposal is not ready (not `AWAITING_DECISION` + `READY` with a decision) | 409 | Zatwierdzenie jest możliwe tylko dla gotowej propozycji |
| `GET /api/cases/{id}/image` without an image | 404 | Nie znaleziono zdjęcia |

### `GET /api/cases/{id}`
`200 CaseView`; `404` "Nie znaleziono sprawy". Restores everything after a reload (AC-37).

### `GET /api/cases/{id}/image`
`200 image/jpeg` (reduced copy), with `Cache-Control: private, max-age=3600`; `404` if there is none.

### `POST /api/cases/{id}/retry` (→ text/event-stream)
`409` "Sprawa nie wymaga ponowienia" unless the status is `FAILED`; `409` while the case is `PROCESSING`. Otherwise the same stream as on submit, without the `case` event.

### `POST /api/cases/{id}/messages` (JSON → text/event-stream)
- **Input:** `content` with 1–2000 characters. Otherwise `400` "Wiadomość może mieć maksymalnie 2000 znaków" (AC-36) or "Wiadomość nie może być pusta".
- **Status:** allowed in every status except `PROCESSING`, including `CLOSED`, where the chat stays usable for questions (AC-41).
- **Concurrency:** a second message on the same case while a reply is still streaming → `409` "Poczekaj na zakończenie odpowiedzi".
- **Output:** `tool`, `delta`, `message` and `error` events.
- **Failure:** a model failure produces an `error` event with "Nie udało się uzyskać odpowiedzi" (PRD 9.2), and the failed reply is saved with status `failed`.

### `POST /api/cases/{id}/decision`
- **CONFIRM:** allowed only when the status is `AWAITING_DECISION` and the next step is `READY`. Stores the proposal decision with `source=AI` and `differsFromProposal=false`.
- **MANUAL:** requires a decision and a justification. A missing justification → `400` "Podaj uzasadnienie decyzji" (AC-39). Stores `source=HUMAN` and `differsFromProposal = (decision ≠ proposal decision)`. The comparison uses the code-derived precedence proposal (003), which exists even when the AGENT stage failed. When JEV failed and no hard rule decided the case, the proposal decision is none and `differsFromProposal` is null.
- **Errors:** `409` "Decyzja została już zapisana" when `CLOSED`; `409` when `PROCESSING`.
- **Output:** `200 CaseView`.

---

## 6. Technical Decisions

### D-001-1 The pipeline is decoupled from the HTTP stream
**Status:** Accepted
**Date:** 2026-12-03
**Context:** Browsers can close the tab or lose the connection during the 60 s pipeline. AC-42 requires every submitted case to be saved.
**Decision:** The pipeline runs on its own virtual thread and writes to the database after each stage. The `SseEmitter` only observes it: a failed `send()` marks the sink as detached, and the pipeline continues without it.
**Rejected alternatives:**
- Cancelling the pipeline on disconnect: it leaves half-processed cases and wastes completed model calls.
**Consequences:**
- (+) No lost cases. The user can reopen the case by its URL.
- (-) Model costs are spent even when nobody watches. This is acceptable.
**Review trigger:** If users frequently abandon submissions on purpose (more than 10% of cases never viewed).

### D-001-2 Validation messages are produced by the backend and mirrored in the frontend
**Status:** Accepted
**Date:** 2026-12-03
**Context:** The PRD fixes exact Polish messages and requires both on-blur and on-submit validation.
**Decision:** The backend is authoritative and returns field errors with the exact PRD strings. The frontend implements the same rules for instant feedback, using the limits from `GET /api/config` so the two sides cannot drift.
**Rejected alternatives:**
- Frontend-only validation: it can be bypassed.
- Backend-only validation: there would be no on-blur feedback.
**Consequences:**
- (+) Consistent messages.
- (-) The rules are duplicated, so both sides need tests.
**Review trigger:** If a validation message changes in the PRD.

### D-001-3 Magic-byte detection with a hand-written signature check
**Status:** Accepted
**Date:** 2026-12-03
**Context:** Three formats are allowed, and the extension is not reliable.
**Decision:** Check the first 12 bytes in code:
- JPEG: `FF D8 FF`
- PNG: `89 50 4E 47 0D 0A 1A 0A`
- WebP: `RIFF` followed by 4 bytes, then `WEBP`

Then decode with ImageIO. Call `ImageIO.scanForPlugins()` at startup, so that the TwelveMonkeys plug-ins register inside the Boot fat jar. A startup self-check must decode `laptop-2.webp`. If it fails, startup fails.
**Rejected alternatives:**
- Apache Tika: about 800 KB of dependencies for three signatures.
**Consequences:**
- (+) No dependency and fully unit-testable with the real example images.
- (-) Adding a format later requires adding its signature by hand.
**Review trigger:** If HEIC or other formats must be accepted.

---

## 7. Diagrams

### Component diagram
```mermaid
classDiagram
  class CaseController {
    +submit(multipart) SseEmitter
    +get(id) CaseView
    +image(id) bytes
    +retry(id) SseEmitter
    +decide(id, DecisionRequest) CaseView
  }
  class CaseSubmissionValidator
  class ImageNormalizer {
    +detectFormat(bytes)
    +normalize(bytes) ReducedImage
  }
  class OrderLookupService
  class CasePipeline {
    +run(caseId, fromStage, sink)
  }
  class StageEventSink {
    +stage(stage, status)
    +done(nextStep)
    +heartbeat()
  }
  class ImageAnalysisStage
  class RulesStage
  class JevStage
  class AgentStage
  class FinalDecisionService
  class CaseRepository
  CaseController --> CaseSubmissionValidator
  CaseController --> ImageNormalizer
  CaseController --> OrderLookupService
  CaseController --> CasePipeline
  CaseController --> FinalDecisionService
  CasePipeline --> StageEventSink
  CasePipeline --> ImageAnalysisStage
  CasePipeline --> RulesStage
  CasePipeline --> JevStage
  CasePipeline --> AgentStage
  CasePipeline --> CaseRepository
  FinalDecisionService --> CaseRepository
```

### Case status state diagram
```mermaid
stateDiagram-v2
  [*] --> PROCESSING: POST /api/cases (valid)
  PROCESSING --> AWAITING_DECISION: all stages completed
  PROCESSING --> FAILED: model stage failed (rules saved)
  FAILED --> PROCESSING: POST retry
  AWAITING_DECISION --> CLOSED: CONFIRM (next step READY) or MANUAL
  FAILED --> CLOSED: MANUAL decision
  CLOSED --> [*]
```

### Validation failure sequence
```mermaid
sequenceDiagram
  participant UI as Angular
  participant API as CaseController
  participant V as CaseSubmissionValidator
  UI->>API: POST /api/cases (multipart)
  API->>V: validate(form, image bytes)
  V-->>API: field errors (Polish)
  API-->>UI: 400 problem+json {fieldErrors}
  Note over UI: No stream is opened; the form shows errors under fields
```

### Order lookup sequence
```mermaid
sequenceDiagram
  participant UI as Angular
  participant API as OrderController
  participant S as OrderLookupService
  participant DB as SQLite
  UI->>API: GET /api/orders/1234 (on blur)
  API->>S: lookup(1234)
  S->>DB: order + items + products + customer country
  S->>DB: historical complaints + app cases of the same customer
  alt found
    S-->>API: order, items, history (5 + remaining count)
    API-->>UI: 200
  else not found
    API-->>UI: 404 "Nie znaleziono zamówienia o numerze 1234"
  end
```

---

## 8. Testing Strategy

### Test scenarios for this area

| Scenario | Type | Input | Expected output | Edge cases |
|---|---|---|---|---|
| Field validation messages | Unit (validator) | Each invalid field from AC-09…AC-12 | Exact Polish message per field | Purchase date equal to the business date → valid |
| Reason category vs type | Unit | RETURN + BATTERY_ISSUE | Field error | — |
| Signature detection | Unit | The 5 files in `assets/example-images/` | JPEG ×4 (including `laptop-1.png`), WebP ×1 | Text bytes renamed `.png` → format error; 10 MB + 1 byte → size error. These inputs are byte sequences built in the test, not images |
| Resize | Unit | `laptop-1.png` (3024×3135) and `phone-2.jpeg` (387×516) | Longest edge ≤ 1568; small images not upscaled; output JPEG | WebP with alpha → flattened RGB |
| Order lookup | Integration (SQLite, no model) | Existing order with 1, 2 and 3 items; unknown number | Items, preselection rule data, history ≤ 5 + remaining; 404 message | Cancelled and pending orders |
| Submit stream | Integration (real endpoints) | Valid complaint with `phone-1.jpg` | Events: `case`, 4 × (`STARTED`, `COMPLETED`), `done`; case `AWAITING_DECISION` | Client closes the stream after `case` → case still completes in the database |
| Real stage failure | Integration (real endpoints) | Test context with `app.timeouts.jev=1ms` | JEV `FAILED`; status `FAILED`; rules saved; next step `NEEDS_REVIEW` | Invalid `IMAGE_MODEL` id → IMAGE fails with the real 4xx |
| Retry | Integration (real endpoints) | The failed case above, normal timeout | Only JEV and AGENT rerun (StageRun attempts); IMAGE not called again | Retry on an `AWAITING_DECISION` case → 409 |
| Decision rules | Integration (SQLite) | CONFIRM on `NEEDS_REVIEW`; MANUAL without a justification; second decision | 409; 400 "Podaj uzasadnienie decyzji"; 409 | MANUAL equal to the proposal → `differsFromProposal=false` |

### Technical acceptance criteria

- TAC-001-01: A valid submission produces SSE events in the order `case`, then `STARTED`/`COMPLETED` for IMAGE, RULES, JEV and AGENT, then `done`. No `stage` event follows `done`.
- TAC-001-02: Disconnecting the client after the `case` event does not stop processing. The case reaches `AWAITING_DECISION` or `FAILED` in the database.
- TAC-001-03: Every validation message in AC-09…AC-12, AC-36 and AC-39 is returned verbatim by the backend.
- TAC-001-04: `laptop-1.png` is accepted as JPEG, and its stored copy has a longest edge of ≤ 1568 px and a size of ≤ 600 KB.
- TAC-001-05: The startup self-check fails the application start when WebP decoding is unavailable.
- TAC-001-06: A retry reruns exactly the failed stage and the stages after it; `StageRun` rows prove that the earlier stages were not called again.
- TAC-001-07: The order lookup responds in ≤ 2 s for any order in the sample data (measured in the integration test).
