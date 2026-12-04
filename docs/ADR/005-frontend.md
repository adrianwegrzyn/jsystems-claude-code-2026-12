# ADR-005: Frontend — Angular 22 and Angular Material

**Date:** 2026-12-03
**Status:** Accepted
**Relates to:** [`000-main-architecture.md`](000-main-architecture.md)

---

## 1. Scope

This ADR covers the Angular application in `app/frontend`:
- initialisation;
- structure and routing;
- state handling;
- forms;
- the streaming client for SSE over POST;
- chat components;
- each screen from PRD Section 9;
- theming from the design tokens;
- frontend unit testing.

E2E tests are specified in [008](008-testing-and-evaluation.md). The backend contracts consumed here are in [001](001-backend-api.md), [006](006-analytics-chat.md) and [007](007-override-statistics.md).

---

## 2. Technology Documentation References

| Library | Version | Context7 ID or official docs | Used for |
|---|---|---|---|
| Angular | 22.3.2 (CLI / build 22.3.0) | https://angular.dev/reference/versions · https://angular.dev/guide/http/making-requests · https://angular.dev/guide/testing | Framework, HttpClient, testing |
| Angular Material / CDK | 22.3.2 | https://material.angular.dev/guide/theming | Components, M3 theming |
| ngx-markdown | 22.1.1 (peer: marked ^17 or ^18) | https://github.com/jfcere/ngx-markdown | Rendering agent Markdown, sanitised |
| eventsource-parser | 4.1.3 | https://github.com/rexxars/eventsource-parser | Parsing SSE text chunks |
| Vitest | 5.1.x (via `@angular/build:unit-test`, jsdom) | https://angular.dev/guide/testing | Unit and component tests |
| Poppins (Google Fonts) | — | `docs/design-guidelines.md` → Typography | Brand font |

Context7 IDs: see [000 Section 2](000-main-architecture.md#2-technology-documentation-references) (resolved 2026-12-04). TypeScript must be `>=6.0 <6.1` for Angular 22. Node 24.22 on the VMs satisfies Angular 22's `^24.15.0` engine.

---

## 3. Component Design

### 3.1 Initialisation (performed once by the implementing agent, PowerShell)

1. From the repository root, run `npx -y @angular/cli@22.3 new frontend --directory app/frontend --style=scss --ssr=false --routing --skip-git --defaults --interactive=false`.
   - Defaults confirmed on 2026-12-03: standalone components, zoneless change detection (no zone.js), Vitest with jsdom as the unit test runner, 2025 file naming (`app.ts`).
2. In `app/frontend`, run `npx ng add @angular/material`. Its only options are `project` and `theme`; pick any prebuilt theme, because it is replaced in step 5.
3. Install `ngx-markdown@22.1.1`, `marked@18` and `eventsource-parser@4.1.3` with npm. Commit `package-lock.json`.
4. Add `proxy.conf.json` mapping `/api` to `http://localhost:8080`, and reference it from the `serve` target.
5. Replace the theme with the brand theme (Section 3.7). Copy `assets/logo.svg` and `assets/favicon.png` into the app's `public/` folder.
6. Create `app/frontend/pom.xml`. It must run, during the Maven lifecycle: `npm ci`, then `npx ng test --watch=false`, then `npx ng build`. A failure fails the Maven build. See 008 for the plugin decision.

### 3.2 Structure and routing

| Route | Component | Phase | Notes |
|---|---|---|---|
| `/` | redirect to `/nowa-sprawa` | 1 | |
| `/nowa-sprawa` | `NewCasePage` | 1 | PRD 9.1 |
| `/sprawa/:id` | `CasePage` | 1 | PRD 9.2; reload restores everything (AC-37) |
| `/analityka` | `AnalyticsPage` | 2 | Route guarded by `features.phase2` from `/api/config` |
| `/statystyki` | `OverrideStatsPage` | 3 | Guarded by `features.phase3` |

Feature routes are lazy-loaded. The shell contains the header:
- `assets/logo.svg` on the left;
- the product name "Hardware Service Decision Copilot";
- the text "Data biznesowa: {RRRR-MM-DD}" from `/api/config` (AC-49);
- navigation *Nowa sprawa*, *Analityka*, *Statystyki zmian decyzji*, where the items of disabled phases are not rendered.

### 3.3 State handling
- Use signals for component and page state, and RxJS only at the HTTP boundary. A small store service per page (`NewCaseStore`, `CaseStore`, `AnalyticsStore`) holds signals and exposes methods. There is no global state library.
- `ConfigService` loads `/api/config` once through an app initializer. The app does not render until it is loaded; if loading fails, a full-page Polish error is shown: "Nie udało się połączyć z serwerem".
- The `resource`/`httpResource` APIs are used for plain GET reads (case view, statistics). They are not used for the streaming POST commands, which are imperative.

### 3.4 Forms
- Use **typed Reactive Forms** with Material form fields (`mat-form-field`, `matInput`, `mat-select`, `mat-datepicker`, `mat-button-toggle-group` for the type).
- Signal forms are stable in Angular 22, but whether they integrate cleanly with Material form fields was not verified. Revisit later (see the review trigger in D-005-1).
- Validators mirror the backend rules and take their limits from `/api/config`. Error messages are the exact PRD strings, shown under the field on blur and on submit.
- **Order lookup:**
  - triggers on blur of the order number field when the value changed and is a positive integer;
  - shows a `mat-progress-spinner` suffix inside the field while loading;
  - the rest of the form stays enabled.
- **Item selection:** a select appears under the order number with the item list. One item is preselected automatically; with 2–3 items the select is required.
- **Autofill:** category, model name and purchase date are filled from the selected item and stay editable (AC-05).
- **Difference warnings:** computed client-side. They appear above the submit button, one line per field in the form "{pole}: formularz „{x}”, zamówienie „{y}”" (AC-06). When no order is loaded, the line "Zamówienie niezweryfikowane — sprawa trafi do weryfikacji" is shown instead.
- **Type change:** clears the reason category (AC-03).
- **Image:** a hidden file input triggered by a Material button. After selection, a thumbnail (object URL) and a *Usuń* button appear. The client checks size and file type for instant feedback; the backend's magic-byte check is authoritative. Only one file is accepted (AC-11).

### 3.5 Streaming client (`SseClient` in `core/`)
- One method, `stream(request) → Observable<SseEvent>`. It works for multipart and JSON POST bodies.
- Implementation:
  - the call uses `HttpClient.request` with `observe: 'events'`, `responseType: 'text'` and `reportDownloadProgress: true`;
  - in Angular 22 the fetch backend is the default and emits `DownloadProgress` events with a cumulative `partialText`;
  - the service takes the new suffix from each event and feeds it to an `eventsource-parser` parser, which emits typed events (001 Section 4).
- Cancellation: unsubscribing aborts the fetch. The *Stop* button and component destruction do this through `takeUntilDestroyed` or an explicit subscription.
- **`reportUploadProgress` must never be set**, because the fetch backend rejects it with error NG02824.
- A non-2xx response with `application/problem+json` is mapped to the field errors or the toast message. The response is checked before any stream is parsed.
- A stream that ends without `done`/`message` is surfaced as the Polish error "Połączenie z serwerem zostało przerwane". For case submission the client then navigates to `/sprawa/{caseId}` if a `case` event was received, because the case continues on the server (D-001-1).

### 3.6 Screens

**New case (PRD 9.1).**
- **Layout:** a single-column form, max 720 px wide. When an order is loaded, a summary card sits on the right in a 2-column CSS grid at ≥1200 px.
- **Summary card:** order number, date, a status chip, the customer's country, the selected item, and the history list (5 entries plus "i {n} więcej"). For cancelled and pending orders the status is highlighted with a warning-style chip: "Zamówienie anulowane" / "Zamówienie w realizacji".
- **Submit:** *Wyślij do analizy* disables the form and shows a `mat-stepper`-style progress list with the 4 stage labels. The current stage has a spinner, completed stages a check mark, and a failed stage an error icon (AC-14).
- **After submission:**
  - on `done`, the app navigates to the case;
  - on validation errors (400), the form is re-enabled and the field errors are shown.

**Case screen (PRD 9.2).**
- **Layout:** a CSS grid of two columns, the chat at 2fr and the panel at 1fr, with a minimum supported width of 1280 px. Mobile layouts are not required.
- **Chat:**
  - the first message is rendered as Markdown, with `###` sections styled as headings;
  - a "Konflikt" section is visually emphasised with the warning colours;
  - the conversation is followed by the composer: a textarea with a character counter of 2000, *Wyślij*, and *Stop* while a reply is streaming;
  - while a reply streams, the composer input is disabled;
  - `tool` events show an inline chip with the Polish label;
  - a failed reply shows "Nie udało się uzyskać odpowiedzi" and *Ponów*;
  - while a retry is in progress and no first message exists yet, the empty state shows "Przygotowuję propozycję…".
- **Panel, top to bottom:**
  1. **Case summary:** a definition list. Differences are shown in warning colour, together with "Zamówienie niezweryfikowane" when applicable.
  2. **Image:** a thumbnail from `/api/cases/{id}/image` and the image description text.
  3. **Rules:** a `mat-table` with the columns ID, Nazwa, Wynik (a coloured chip), Dane wejściowe.
  4. **Jev judgments:** one row per judgment with:
     - the value;
     - a probability bar (a CDK-free custom element with `role="meter"` and aria values) and the percentage;
     - the threshold;
     - a "niska pewność" chip when the probability is below the threshold;
     - for an inapplicable J1, the text "nie dotyczy".
  5. **Next step:** a badge with the one-line reason.
  6. **Decision controls (AC-38/39):**
     - with *Propozycja gotowa*: *Zatwierdź decyzję* (primary) and *Zmień decyzję* (outline), which reveals the manual form;
     - otherwise: only the manual form, with a decision select and a required justification textarea, and *Zapisz decyzję*.
  - **After the decision:** the controls are replaced by the decision, its source ("AI" / "Konsultant"), the justification and the time (AC-41).
  - **Error state:** "Etap {nazwa} nie powiódł się" and *Spróbuj ponownie* in place of the missing section. A retry uses the same stage progress list inline (AC-43, AC-44).

**Analytics (PRD 9.3, Phase 2).**
- A full-width chat. When the conversation is empty, example questions are shown as `mat-chip` options.
- An answer consists of the summary Markdown, then a `mat-table` with the headers and a row count. When the result is truncated, the line "Wynik obcięty do {limit} wierszy" is added.
- A *Pokaż SQL* toggle reveals the read-only SQL in a monospace block.
- Clarification messages show quick-reply chips; clicking one sends that text as the user's message.
- *Nowa rozmowa* creates a new session.

**Override statistics (PRD 9.4, Phase 3).**
- A Material date-range picker, a summary line, and three `mat-table`s: by type, by reason category, by product.
- Empty state: "Brak zakończonych spraw w wybranym okresie".

### 3.7 Theming (design tokens → Material M3)
- The source of truth is `assets/design-tokens.json`, together with `docs/design-guidelines.md`.
- In `styles.scss`, apply `mat.theme()` with:
  - a primary palette generated from `#800000`, using `ng generate @angular/material:theme-color` and committing the generated palette file;
  - a tertiary palette from the accent `#1565C0`;
  - `theme-type: light` set explicitly. The default follows the OS dark mode, which is not wanted.
  - typography `plain-family` and `brand-family` set to Poppins with the fallback stack from the guidelines;
  - density 0.
- Exact brand values are set with theme overrides: primary `#800000`, on-primary white, error `#C62828`.
- Component overrides:
  - buttons: pill radius (50 px) for primary actions; the compact radius of 8 px for the chat *Wyślij*;
  - form fields: outline appearance with an 8 px radius;
  - cards: 16 px radius with the `cardSoft` shadow.
- Status chips use the success, warning and error pill colours from the tokens:
  - *Propozycja gotowa* = success;
  - *Wymaga weryfikacji* = warning;
  - *Dopytaj klienta* = accent outline;
  - failed or *niespełniona* = error.
- Load Poppins weights 400/500/700/800 from Google Fonts in `index.html`, as in the guidelines.
- `brand.logoRed` is used only inside the logo, never as a UI colour.
- Custom components use only `--mat-sys-*` variables and token-derived CSS custom properties. No hard-coded hex values outside the theme file.

---

## 4. Data Structures

TypeScript interfaces mirror the backend DTOs (001 Section 4): `AppConfig`, `OrderLookup`, `CaseSubmission`, `CaseView`, `RuleResult`, `Judgment`, `Proposal`, `ChatMessage`, `SseEvent` (a discriminated union on `type`: `case`, `stage`, `done`, `delta`, `tool`, `message`, `error`), `AnalyticsMessage`, `OverrideStats`. Enum codes stay as string literal unions. Polish labels come from `AppConfig` and are never hard-coded in more than one place.

---

## 5. Interface Contracts

| Service | Method | Backend endpoint |
|---|---|---|
| `ConfigService` | `load()` | `GET /api/config` |
| `OrderService` | `lookup(orderNumber)` | `GET /api/orders/{n}` |
| `CaseService` | `submit(form, file) → Observable<SseEvent>` | `POST /api/cases` |
| | `get(id)` | `GET /api/cases/{id}` |
| | `retry(id) → Observable<SseEvent>` | `POST /api/cases/{id}/retry` |
| | `sendMessage(id, text) → Observable<SseEvent>` | `POST /api/cases/{id}/messages` |
| | `decide(id, request)` | `POST /api/cases/{id}/decision` |
| `AnalyticsService` | `newSession()`, `send(sessionId, text) → Observable<SseEvent>`, `get(sessionId)` | 006 |
| `StatsService` | `overrides(from, to)` | 007 |

---

## 6. Technical Decisions

### D-005-1 Typed Reactive Forms rather than signal forms
**Status:** Accepted
**Date:** 2026-12-03
**Context:** Signal forms became stable in Angular 22. Their integration with Material form fields (`matInput` with the signal-form field directive) was not verified during research.
**Decision:** Use typed Reactive Forms for the new-case and decision forms.
**Rejected alternatives:**
- Signal forms: a risk of integration gaps with Material error states and the datepicker in a time-boxed PoC.
**Consequences:**
- (+) A well-documented integration with Material.
- (-) Some RxJS glue code is needed (`valueChanges`) next to signals.
**Review trigger:** When Angular Material documents signal-form support for all used controls.

### D-005-2 HttpClient-based SSE parsing for all streams
**Status:** Accepted
**Date:** 2026-12-03
**Context:**
- `EventSource` supports only GET without a body, and submission is a multipart POST.
- `@microsoft/fetch-event-source` was last released in 2021.
**Decision:** Use `HttpClient` with download progress (`partialText`) plus `eventsource-parser`, wrapped in one `SseClient`.
**Rejected alternatives:**
- Raw `fetch` with `EventSourceParserStream`: it bypasses interceptors and cannot be tested with `HttpTestingController`.
- `@microsoft/fetch-event-source`: unmaintained.
**Consequences:**
- (+) One tested code path, cancellable by unsubscribing.
- (-) `partialText` accumulates the whole body, which is fine for chat-sized responses.
- (-) Whether the `ng serve` proxy buffers SSE is **unverified**. The first frontend task is a spike that streams a real chat reply through the proxy and checks that deltas arrive incrementally. If they are buffered, the backend must send `Cache-Control: no-cache`, `X-Accel-Buffering: no` and flush, and the proxy configuration must be adjusted.
**Review trigger:** If the spike shows buffering that cannot be fixed by headers or proxy options.

### D-005-3 Markdown rendering with sanitisation
**Status:** Accepted
**Date:** 2026-12-03
**Context:** Agent messages are Markdown and can contain text derived from customer input, so they are a potential injection vector.
**Decision:** Render with ngx-markdown, whose default sanitisation is Angular's DomSanitizer HTML context. Raw HTML in model output is not rendered. User messages are rendered as plain text.
**Rejected alternatives:**
- `innerHTML` with marked alone: unsafe.
**Consequences:**
- (+) No script injection through model output.
- (-) Rich HTML is not available, and none is needed.
**Review trigger:** If tables in Markdown are needed in the case chat (they are covered by `mat-table` in analytics).

---

## 7. Diagrams

### Component diagram
```mermaid
classDiagram
  class AppShell {
    header, nav, business date
  }
  class NewCasePage
  class CasePage
  class AnalyticsPage
  class OverrideStatsPage
  class ChatPanel {
    messages, composer, stop
  }
  class DecisionPanel {
    summary, image, rules, judgments, next step, controls
  }
  class StageProgress
  class SseClient {
    +stream(request) Observable~SseEvent~
  }
  class CaseStore
  AppShell --> NewCasePage
  AppShell --> CasePage
  AppShell --> AnalyticsPage
  AppShell --> OverrideStatsPage
  NewCasePage --> StageProgress
  CasePage --> ChatPanel
  CasePage --> DecisionPanel
  CasePage --> CaseStore
  CaseStore --> SseClient
  NewCasePage --> SseClient
  AnalyticsPage --> ChatPanel
```

### Submission from the UI
```mermaid
sequenceDiagram
  actor A as Support agent
  participant F as NewCasePage
  participant S as SseClient
  participant B as Backend
  A->>F: Click "Wyślij do analizy"
  F->>F: Client validation (same messages as backend)
  F->>S: stream(POST /api/cases multipart)
  S->>B: fetch (download progress)
  B-->>S: event case {caseId}
  S-->>F: case → remember caseId
  loop stages
    B-->>S: event stage {...}
    S-->>F: update StageProgress
  end
  B-->>S: event done
  S-->>F: done → router.navigate(/sprawa/caseId)
  Note over F,S: Stream ends without done but caseId known → navigate anyway
```

### Chat reply with stop
```mermaid
sequenceDiagram
  actor A as Support agent
  participant C as ChatPanel
  participant S as SseClient
  participant B as Backend
  A->>C: Send message
  C->>S: stream(POST /messages)
  B-->>S: tool / delta events
  S-->>C: append text incrementally
  A->>C: Click Stop
  C->>S: unsubscribe → fetch aborted
  C->>C: Mark message as stopped (server saves partial)
```

---

## 8. Testing Strategy

### Test scenarios for this area

| Scenario | Type | Input | Expected output | Edge cases |
|---|---|---|---|---|
| Form field order and labels | Component (Vitest) | Render NewCasePage | Fields in the AC-01 order; "(wymagane)" on the description for a complaint | — |
| Reason categories per type | Component | Toggle the type | Lists exactly as in AC-03; selection cleared | — |
| Validation messages | Component | Invalid inputs | Exact PRD strings under the fields, on blur and on submit | Purchase date = business date → valid |
| Difference warnings | Component | Edited model and date versus the selected item | One line per differing field with both values; submit enabled | No order → "Zamówienie niezweryfikowane…" line |
| SseClient parsing | Unit | `HttpTestingController` with `DownloadProgress` events whose `partialText` splits events mid-line | Correct typed events in order | Stream ends without `done` → error event; problem+json 400 → mapped errors |
| Decision controls | Component | Case views with each next step and status | Controls exactly per AC-38; justification required (AC-39); final view per AC-41 | FAILED case → manual form + retry |
| Probability bar a11y | Component | A judgment of 0.734 with threshold 0.8 | Shows "73%", `aria-valuenow` = 73, "niska pewność" | — |
| Phase navigation | Component | Config with phase2 = false | No *Analityka* link; the route redirects | — |

These are frontend unit tests of UI logic. They do not stand in for the backend or the models. The real flows are covered by E2E against the real stack (008).

### Technical acceptance criteria

- TAC-005-01: `npx ng test --watch=false` and `npx ng build` pass without errors or warnings inside `.\mvnw verify`.
- TAC-005-02: No UI string visible to the user is in English. A Playwright check in 008 scans the rendered text of each screen against an allowlist of brand and product names.
- TAC-005-03: Streamed chat text appears incrementally through the `ng serve` proxy: at least 3 distinct render updates before `message` for a reply longer than 200 characters (verified in E2E).
- TAC-005-04: The theme file is the only place with hex colours. A search for hex colours in `src/app/**` returns none.
- TAC-005-05: Screens match the brand reference (`assets/homepage.png`, the tokens): maroon primary buttons with the pill radius and Poppins font. Confirmed with screenshots during Manual QA.
