# Brief hsdc-T19 — Case page: decision panel, decisions, retry

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T19 |
| Worker | Claude Code subagent, Sonnet 5.5 |
| Runs in parallel with | T16 (backend chat), possibly T18 (new-case page). Touch only your files. |
| Shell | Bash (Git Bash). npm inside `app/frontend`; Maven `./mvnw` inside `app/`. Repository root `d:\projects\jsystems-claude-code-2026-12`; absolute paths. |

## Goal and observable outcome
`/sprawa/:id` shows the case in a two-column grid (chat column 2fr — left as a mount point for T20 — and the panel 1fr) with panel sections 1–6 of ADR-005 §3.6, decision controls exactly per AC-38/AC-39, the saved-decision view per AC-41, and the error state with *Spróbuj ponownie* that reruns the failed stages through `POST /api/cases/{id}/retry` with an inline stage-progress list, then reloads the case.

## Specification (source of truth)
`docs/ADR/005-frontend.md` §3.2, **§3.3, §3.5, §3.6 "Case screen"**, §3.7, §8 rows "Decision controls" and "Probability bar a11y", TAC-005-01, TAC-005-02, TAC-005-04, TAC-005-05. `docs/ADR/001-backend-api.md` §4 (`CaseView`, SSE events), §5 `GET /api/cases/{id}`, `GET /api/cases/{id}/image`, `POST /api/cases/{id}/decision` (+ message table), `POST /api/cases/{id}/retry`. `docs/PRD.md` §9.2, AC-32, AC-37…AC-41, AC-43, AC-44, flow 4.9. `docs/design-guidelines.md` and `assets/homepage.png` (brand). Use Context7 for Angular 22 / Angular Material APIs (`httpResource`, `mat-table`, signals, zoneless testing) matched to `app/frontend/package-lock.json`.

## Existing code (committed — read, do not edit)
- `core/config.service.ts` (`decisionLabels`, `nextStepLabels`, `stageLabels`, limits), `core/sse-client.ts` (`stream(request)` → typed events; use it for retry), `core/sse-event.ts`, `core/api-error.ts`.
- `features/case/case.page.ts` is a stub bound to the `:id` input; the route already exists in `app.routes.ts`.
- Backend: `cases/view/CaseView` (read it for exact field names and nullability), `cases/decision/DecisionRequest(action CONFIRM|MANUAL, decision, justification)`.

## Design (fixed)
- `features/case/case.store.ts` (signals): loads `CaseView` (`httpResource` for the GET), `confirm()`, `saveManual(decision, justification)`, `retry()` (stream; stage events update the progress list; on `done` reload the view). Problem+json/text errors from the decision endpoint → shown under the controls with the backend text.
- `features/case/case.page.*`: the grid; a left column element `<section class="case-chat" aria-label="Rozmowa">` containing only a placeholder slot for T20 (T20 mounts the chat there after your commit) — render nothing else inside it.
- `features/case/panel/**` components, top to bottom: (1) case summary definition list with differences in warning colour and "Zamówienie niezweryfikowane" when applicable; (2) image thumbnail from `imageUrl` + description text; (3) rules `mat-table` (ID, Nazwa, Wynik chip, Dane wejściowe); (4) judgments with `shared/probability-bar` (`role="meter"`, `aria-valuenow` as an integer percent, visible "73%"), threshold, "niska pewność" chip when below threshold, "nie dotyczy" for an inapplicable J1; (5) next-step badge + reason line; (6) decision controls / saved decision.
- Decision controls: `READY` + `AWAITING_DECISION` with a decision → *Zatwierdź decyzję* (primary) and *Zmień decyzję* (outline, reveals the manual form); otherwise the manual form only (decision select with Polish labels from config, justification textarea with a 2000 counter, *Zapisz decyzję*); empty justification → "Podaj uzasadnienie decyzji" (client-side, same text as the backend). `CLOSED` → decision, source ("AI" / "Konsultant"), justification, time; no controls. `PROCESSING` → no controls, a short Polish note.
- Error state: when `status = FAILED`, show "Etap {stageLabel} nie powiódł się" and *Spróbuj ponownie* in place of the missing section; retry uses `shared/stage-progress` inline.
- `shared/stage-progress/**`: the 4-stage progress list of ADR-005 §3.6 (spinner / check / error icon, Polish labels from config). **You own it now**; T18 will reuse it unchanged.
- `shared/status-badge/**`: status and next-step badges. No hex colours outside the theme (TAC-005-04); Polish UI text only.

## Test data rule (root AGENTS.md)
Component specs may stub `HttpClient` responses (this is UI logic, not a model mock), but **every stubbed `CaseView` must be copied verbatim from the real captures** listed under "Captures" below (orchestrator-made, real stack). Do not invent fields or shapes; trim nothing except what a test does not need, and say which capture each fixture comes from.

## Steps (failing tests first)
1. Red (Vitest): `decision-controls.spec` (each next step × status: READY → both buttons; NEEDS_REVIEW / ASK_CUSTOMER → manual only; CLOSED → saved view per AC-41; FAILED → manual form + retry button; missing justification message), `probability-bar.spec` (0.734 / 0.8 → "73%", `aria-valuenow`=73, "niska pewność"), `rules-table.spec`, `case.page.spec` (sections in order, chat column present and empty), `case.store.spec` (retry stage events update progress, reload on `done`; problem+json error text shown).
2. Record the Red output. Implement. Green.
3. `cd app/frontend && npx ng test --watch=false && npx ng build` (no warnings), then `./mvnw -pl frontend verify` from `app/` green; record counts.
4. Do not start the app; the orchestrator does Manual QA (confirm, override flow 4.9, failure + retry with `APP_TIMEOUTS_JEV=1ms`, screenshots vs the brand reference).

## Editable files
`app/frontend/src/app/features/case/**`, `app/frontend/src/app/shared/probability-bar/**`, `app/frontend/src/app/shared/status-badge/**`, `app/frontend/src/app/shared/stage-progress/**`. Nothing else (no `core/**`, theme, `package.json`, routes); if you need a change there, stop and report it with the exact change.

## Forbidden
Git writes; editing other files; skipped or focused tests (`.only`, `.skip`); hex colours in `src/app/**`; English UI text; inventing API shapes; starting the app or `ng serve`; deleting files; reading `.env`.

## Parallel-run rules
Never start the app or `ng serve`; never delete files; no git writes. If `npm ci` hits EBUSY/EPERM, stop and report (an orphaned process holds `node_modules`; the orchestrator asks the user).

## Handoff
Changed files; Red output; final Vitest counts + `ng build` output (no warnings) + Maven BUILD line; which capture each fixture comes from; any change you need outside your files; contradictions between the ADRs and `CaseView`.

## Captures (orchestrator, before dispatch)
Real responses captured on 2026-12-04 from the running backend after T15 (status line, headers and body), in the folder `C:/Users/labuser/AppData/Local/Temp/claude/s/647876592748/scratchpad/qa/`:
- `view-1-needs-review.http`: complaint, `AWAITING_DECISION`, `NEEDS_REVIEW`, agent conflict present (`conflict.aiSide` / `otherSide` are Polish text);
- `view-2-ready.http`: day-15 return, `AWAITING_DECISION`, `READY`, decided by a hard rule;
- `view-2-closed.http`: the same case after CONFIRM: `CLOSED`, `finalDecision` {decision, source `AI`, justification null, differsFromProposal false, decidedAt};
- `view-3-failed.http`: JEV failed: `FAILED`, `failedStage` `JEV`, `proposal.decision` null with reason line "Brak propozycji — decyzję podejmuje konsultant", **`judgments` is `null`** (not an empty list), no messages, stage `JEV` with `error` {code `MODEL_TIMEOUT`, httpStatus null}.

Decision endpoint texts (real problem+json `detail`): CONFIRM when not ready → 409 "Zatwierdzenie jest możliwe tylko dla gotowej propozycji"; MANUAL with an empty justification → 400 "Podaj uzasadnienie decyzji"; any decision on `CLOSED` → 409 "Decyzja została już zapisana". `GET /api/cases/{id}/image` → 200 `image/jpeg`.

**Fixture rule (stricter than the root rule):** copy the JSON *shape* verbatim (keys, nesting, enum codes, nulls), but replace every model-authored value — image description texts, judgment values and probabilities, `messages[].content`, conflict texts — with obviously synthetic values chosen by the test (for example probability 0.734 for the a11y case, "Tekst testowy opisu zdjęcia."). No model output is stored in test fixtures. Read the captures; do not copy them into the repository.
