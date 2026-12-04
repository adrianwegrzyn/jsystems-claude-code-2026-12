# Brief hsdc-T18 — New-case page

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T18 |
| Worker | Claude Code subagent, Sonnet 5.5 |
| Runs in parallel with | T16 (backend chat), possibly T20 (chat components). Touch only your files. |
| Shell | Bash (Git Bash). npm inside `app/frontend`; Maven `./mvnw` inside `app/`. Repository root `d:\projects\jsystems-claude-code-2026-12`; absolute paths. |

## Goal and observable outcome
`/nowa-sprawa` is the form of PRD §9.1 / AC-01…AC-14: fields in the AC-01 order, order lookup on blur with a spinner, item select (preselected for one item, required for 2–3), autofill that stays editable, client-side difference warnings, the order summary card with history, exact Polish validation messages on blur and on submit, one image with a thumbnail and *Usuń*, and *Wyślij do analizy* that disables the form, shows the 4-stage progress inline and navigates to `/sprawa/{id}` on `done` (or after a `case` event when the stream breaks).

## Specification (source of truth)
`docs/ADR/005-frontend.md` §3.3, **§3.4 Forms, §3.5 Streaming client, §3.6 "New case"**, §3.7, D-005-1, D-005-2, §7 "Submission from the UI", §8 rows "Form field order and labels", "Reason categories per type", "Validation messages", "Difference warnings", TAC-005-01, TAC-005-02, TAC-005-04, TAC-005-05. `docs/ADR/001-backend-api.md` §4 (`CaseSubmission`, `OrderLookupResponse`, `ConfigResponse`, SSE events), §5 `GET /api/orders/{number}`, `POST /api/cases` (+ the message table). `docs/PRD.md` §9.1, flows 4.1, 4.7, AC-01…AC-14. `docs/design-guidelines.md`, `assets/homepage.png`. Use Context7 for Angular 22 typed Reactive Forms, Angular Material (`mat-form-field`, `mat-select`, `mat-datepicker`, `mat-button-toggle-group`, `mat-progress-spinner`) matched to `app/frontend/package-lock.json`.

## Existing code (committed — read, do not edit)
- `core/config.service.ts` (limits, `equipmentCategories`, `reasonCategories` per type, labels, business date), `core/sse-client.ts` (`stream(request)` → typed events; multipart works), `core/sse-event.ts`, `core/api-error.ts` (problem+json → field errors).
- `shared/stage-progress/` (T19): `StageProgress` takes `steps: StageStep[]`; `stage-steps.ts` exports `STAGE_ORDER`, `initialSteps(labels, firstPending?)`, `applyStageEvent(steps, {stage, status})`. Reuse unchanged.
- `shared/status-badge/` (T19) for the order status chip if useful.
- `features/new-case/new-case.page.ts` is a stub; the route exists.

## Proxy spike (done by the orchestrator, 2026-12-04)
A real multipart submission through `npx ng serve` (`proxy.conf.json`, `/api` → `:8080`) delivered every SSE event incrementally (IMAGE COMPLETED 4 s after STARTED, AGENT COMPLETED 10 s after STARTED, `done` last). **No D-005-2 fix is needed**; do not change the proxy config.

## Design (fixed)
- `features/new-case/new-case.store.ts` (signals): order lookup (`GET /api/orders/{n}` on blur when the value changed and is a positive integer; 404 → the exact backend text "Nie znaleziono zamówienia o numerze {n}" under the field, submission stays enabled; 400 → field error), submission through `SseClient` (multipart: part `case` = JSON `CaseSubmission` with `type: application/json`, part `image` = the file), stage steps, navigation.
- `features/new-case/new-case.page.*`: typed Reactive Form per ADR-005 §3.4; layout max 720 px single column, the summary card on the right in a 2-column grid at ≥ 1200 px; validators mirror the backend and take limits from config; messages are the exact PRD/ADR-001 strings (see the 400 capture below); the type toggle clears the reason category; description label "(wymagane)" for *Reklamacja*; image: hidden file input + Material button, thumbnail via object URL (revoked on change/destroy), *Usuń*, client-side type (JPEG/PNG/WebP by MIME and extension) and 10 MB checks — the backend magic-byte check stays authoritative.
- `features/new-case/order-summary/**`: order number, date, status chip ("Zamówienie anulowane" / "Zamówienie w realizacji" highlighted as a warning), customer country, selected item, history (5 newest + "i {n} więcej").
- Warnings above the submit button: one line per differing field "{pole}: formularz „{x}”, zamówienie „{y}”"; without a loaded order: "Zamówienie niezweryfikowane — sprawa trafi do weryfikacji".
- After submit: form disabled, `shared/stage-progress` inline; on `done` navigate to `/sprawa/{caseId}`; on a 400 re-enable the form and show the field errors from `fieldErrors`; when the stream ends without `done` show "Połączenie z serwerem zostało przerwane" and navigate if a `case` event arrived.
- No hex colours outside the theme (TAC-005-04); Polish UI text only.

## Test data rule
Component specs may stub `HttpClient` (UI logic, not a model mock), but every stubbed response copies the **shape** of a real capture below verbatim (keys, nesting, enum codes, nulls). These captures contain no model output (orders, config and validation errors only), so their values may be reused as they are. Say which capture each fixture comes from. Do not copy the capture files into the repository.

## Captures (orchestrator, 2026-12-04, real backend; status line, headers, body)
Folder `C:/Users/labuser/AppData/Local/Temp/claude/s/647876592748/scratchpad/qa18/`:
- `config.http` — `GET /api/config`;
- `order-5026.http` — one item, completed, with history; `order-5042.http` — two items; `order-5022.http` — three items; `order-4401.http` — cancelled; `order-4996.http` — pending;
- `order-9999999.http` — 404 "Nie znaleziono zamówienia o numerze 9999999"; `order-abc.http` — 400 "Numer zamówienia musi być liczbą";
- `submit-400.http` — `POST /api/cases` without an image and with invalid fields: problem+json `fieldErrors` with the exact texts for description, image, equipmentCategory, modelName, purchaseDate and reasonCategory (ignore `order-.http`, an empty leftover).
SSE submission transcripts (event names and data) are in the T15 handoff and in `docs/ADR/001-backend-api.md` §4.

## Steps (failing tests first)
1. Red (Vitest): `new-case.page.spec` (AC-01 field order and labels, "(wymagane)"; AC-02 categories; AC-03 reasons per type and clearing; AC-09/AC-10/AC-11/AC-12 messages on blur and on submit; purchase date = business date is valid), `order-lookup.spec` (blur triggers one request only for a changed positive integer; spinner; one item preselected; 2–3 items → select required; 404 text; autofill editable), `difference-warnings.spec` (one line per differing field with both values; no order → the "niezweryfikowane" line), `submission.spec` (multipart parts; form disabled; stage events update the steps; `done` navigates; 400 maps field errors and re-enables; broken stream after `case` → message + navigation).
2. Record the Red output. Implement. Green.
3. `cd app/frontend && npx ng test --watch=false && npm run build` (no warnings), then `./mvnw -pl frontend verify` from `app/` green; record counts.
4. Do not start the app or `ng serve`; the orchestrator does Manual QA (flow 4.1 form part, 4.7 with each real photo, screenshots vs the brand reference).

## Editable files
`app/frontend/src/app/features/new-case/**`. Nothing else (no `core/**`, `shared/**`, theme, `package.json`, routes, proxy); if you need a change there, stop and report the exact change.

## Forbidden
Git writes; editing other files; skipped or focused tests; hex colours in `src/app/**`; English UI text; inventing API shapes; generating images (use the real files in `assets/example-images/` only if a spec needs a `File`, or a tiny in-memory `File` whose bytes are not an image and which the spec treats as such only for client-side checks); starting the app or `ng serve`; deleting files; reading `.env`.

## Parallel-run rules
Never start the app or `ng serve`; never delete files; no git writes. If `npm ci` hits EBUSY/EPERM, stop and report (an orphaned process holds `node_modules`; the orchestrator asks the user).

## Handoff
Changed files; Red output; final Vitest counts + build output (no warnings) + Maven BUILD line; which capture each fixture comes from; any change you need outside your files; contradictions between the ADRs, the PRD and the captures.
