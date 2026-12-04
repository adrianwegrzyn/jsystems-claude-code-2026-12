# Brief hsdc-T20 — Chat components on the case page

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T20 |
| Worker | Claude Code subagent, Sonnet 5.5 |
| Runs in parallel with | Orchestrator manual QA of T18 (it builds `app/frontend` into a copy in its scratchpad). Touch only your files. |
| Shell | Bash (Git Bash). npm inside `app/frontend`; Maven `./mvnw` inside `app/`. Repository root `d:\projects\jsystems-claude-code-2026-12`; absolute paths. |

## Goal and observable outcome
The `<section class="case-chat">` of `/sprawa/{id}` shows the case conversation: the first agent message rendered as sanitised Markdown with `###` sections as headings and the *Konflikt* section in warning colours; user messages as plain text; a composer (textarea, counter "n/2000", compact *Wyślij*, *Stop* while a reply streams); a reply that grows incrementally from `delta` events, an inline chip per `tool` event, a failed reply with "Nie udało się uzyskać odpowiedzi" and *Ponów*, and a stopped reply kept with its partial text. Reloading the page restores every saved message (AC-37).

## Specification (source of truth)
`docs/ADR/005-frontend.md` §3.3, §3.5, **§3.6 "Case screen" → Chat**, §3.7 (compact *Wyślij*: class `hsdc-btn-compact` already in the theme), **D-005-3** (ngx-markdown, DomSanitizer, raw HTML not rendered, user text plain), §7 "Chat reply with stop", TAC-005-03. `docs/ADR/001-backend-api.md` §4 (SSE `tool`, `delta`, `message`, `error`; `MessageView` in `CaseView.messages`), **§5 `POST /api/cases/{id}/messages`** (+ the message table). `docs/ADR/002-llm-integration.md` §3.6 (the first message's sections, *Konflikt*). `docs/PRD.md` §9.2 (chat part), §11.7, AC-33…AC-37, AC-41. Use Context7 for ngx-markdown 22.1 (`provideMarkdown`, `<markdown [data]>`, sanitisation) and Angular Material 22 (`mat-form-field` textarea with hint/counter, `mat-chip`, buttons) matched to `app/frontend/package-lock.json`.

## Existing code (committed — read, do not edit unless listed as editable)
- `core/sse-client.ts`: `stream({ url, body? })` → typed `SseEvent` observable; unsubscribe aborts the fetch; HTTP errors → `ApiError` (problem+json `detail`); a stream that ends without `done`/`message`/`error` errors. `core/sse-event.ts`, `core/api-error.ts`, `core/config.service.ts` (limits incl. the chat maximum, if present).
- `features/case/case.store.ts` (`view()` = `CaseView` incl. `messages: MessageView[] | null`, `reload()`, `retrying()` for the "Przygotowuję propozycję…" state), `features/case/case.model.ts` (`MessageView {id, role, kind, content, status, createdAt}`), `features/case/case.page.*` with the empty `<section class="case-chat" aria-label="Rozmowa">`.
- `ngx-markdown` 22.1.1 and `marked` 18.4.0 are already in `package.json`; `provideMarkdown()` is **not** yet in `app.config.ts`.

## Backend facts (verified by the orchestrator on the real backend, 2026-12-04)
- Message kinds: `FIRST` (opening agent message), `REPLY` (chat turn), `NOTE` (system note). Roles `USER` / `ASSISTANT`. Statuses `COMPLETE` / `STOPPED` / `FAILED`. There is no "streaming" row: the user message is saved when the request starts, the assistant row once when the reply ends; the `message` event carries its id.
- The first message's conflict block starts with the heading `### Konflikt`.
- Chat is allowed in every status except `PROCESSING` (409 "Sprawa jest w trakcie przetwarzania"), including `CLOSED`.
- A second message while a reply streams → 409 "Poczekaj na zakończenie odpowiedzi". Empty → 400 "Wiadomość nie może być pusta"; 2001 characters → 400 "Wiadomość może mieć maksymalnie 2000 znaków"; unknown case → 404 "Nie znaleziono sprawy".
- A reply may contain several tool rounds; tool events can come before any delta. A number-mismatch note arrives as a final `delta` before `message`, so the streamed text equals the saved text.
- A model failure sends `error` {code, message: "Nie udało się uzyskać odpowiedzi"} and the reply row is saved `FAILED` (possibly with partial text).
- First token 0.8–2.8 s on the real model; a full reply 3–8 s.

## Captures (orchestrator, 2026-12-04, real backend; status line, headers, body)
Folder `C:/Users/labuser/AppData/Local/Temp/claude/s/647876592748/scratchpad/qa20/`:
- `chat-history.http` — `POST /api/cases/7/messages` "Jakie wcześniejsze reklamacje miał ten klient?": headers, then `event:tool` (`get_customer_history`, "Sprawdzam historię klienta"), 36 × `event:delta`, `event:message` {messageId, status COMPLETE}. Note the wire format `event:tool` / `data: {...}` (no space after `event:`).
- `chat-offtopic.sse`, `chat-card.sse` — bodies only (off-topic sentence; `search_product_cards` tool event "Przeszukuję karty produktów").
- `val-q-empty.json.http`, `val-q-long.json.http`, `val-404.http`, `val-409.http` — problem+json errors.
- `view-7-chat.http` — `GET /api/cases/7`: `messages` with FIRST, REPLY pairs and one `STOPPED` assistant reply (13 characters).
- Files with UTF-8 Polish text; read them as UTF-8.

## Test data rule
Component specs may stub `HttpClient` (UI logic, not a model mock), but every stubbed response copies the **shape** of a capture above verbatim (keys, nesting, enum codes, event names, wire format). **Message texts and delta texts in these captures are model output: replace them with synthetic Polish text of your own** (for example "Tekst testowy odpowiedzi."). Never put a model reply from a capture into the repository. Say which capture each fixture copies the shape of. Do not copy capture files into the repository.

## Design (fixed)
- `shared/chat/**` — reusable pieces (the Phase 2 analytics chat will reuse the composer and the message bubble), e.g. `chat-message` (Markdown for assistant, plain text for user, status line for STOPPED "Odpowiedź zatrzymana" and FAILED "Nie udało się uzyskać odpowiedzi" + *Ponów*), `chat-composer` (textarea, counter, *Wyślij*, *Stop*), `tool-chip`, and `case-chat` (the case conversation: list + composer + streaming state). A small signal store for the case chat is fine (`shared/chat/case-chat.store.ts` or inside the component).
- Streaming: `SseClient.stream({ url: '/api/cases/{id}/messages', body: { content } })`. Append the user message at once; append an assistant bubble that grows with each `delta`; `tool` → chip with the Polish label inside that bubble; `message` → mark COMPLETE and keep the id; `error` → FAILED state with *Ponów* (re-sends the same user text as a new message); HTTP 400/404/409 → show the backend `detail` under the composer and re-enable it.
- *Stop*: unsubscribe (aborts the fetch), mark the bubble stopped locally, re-enable the composer; after ~1 s call the store's `reload()` so the saved STOPPED row replaces the local bubble (AC-37 consistency).
- While streaming: textarea and *Wyślij* disabled, *Stop* visible. Counter "n/2000" from config if the limit is there, otherwise 2000; over the limit → the error text "Wiadomość może mieć maksymalnie 2000 znaków" and *Wyślij* disabled; empty/whitespace → *Wyślij* disabled.
- Markdown: `<markdown [data]="content">` with the default sanitisation; `###` headings styled with the brand typography; the section that starts with `### Konflikt` gets a warning container (`--hsdc-warning`, `--hsdc-warning-bg`). Detect it by splitting the Markdown on `### ` headings and rendering each section separately, or by a CSS rule on the rendered heading — your choice, tested.
- Empty state: no messages and `store.retrying()` → "Przygotowuję propozycję…"; no messages otherwise → "Brak wiadomości".
- Auto-scroll to the newest message while streaming. Polish UI text only. No hex colours in `src/app/**` (TAC-005-04).

## Steps (failing tests first)
1. Red (Vitest): `chat-composer.spec` (counter, disabled states, 2001 → message, Enter vs Shift+Enter if you add a shortcut), `chat-message.spec` (assistant Markdown renders a `###` heading; a `<script>`/`<img onerror>` in assistant content is not rendered as HTML; **user text containing `<b>x</b>` is shown literally**; STOPPED and FAILED states; *Konflikt* section has the warning class), `case-chat.spec` (deltas appended incrementally — at least 3 distinct render states for 3 deltas; tool chip; `message` completes; `error` → FAILED + *Ponów* re-sends; Stop unsubscribes the stream (the `HttpTestingController` request is cancelled) and re-enables; 409 detail shown; empty state texts; saved messages from `CaseView.messages` rendered in order).
2. Record the Red output. Implement. Green.
3. Mount: add `provideMarkdown()` to `app/frontend/src/app/app.config.ts`; put `<app-case-chat>` into `features/case/case.page.html` `<section class="case-chat">` with the inputs it needs, the import in `case.page.ts`, and adjust `case.page.spec.ts` only if it must provide Markdown. Nothing else in `features/case/**`.
4. `cd app/frontend && npx ng test --watch=false && npm run build` (no warnings), then `./mvnw -pl frontend verify` from `app/` green; record counts.
5. Do not start the app or `ng serve`; the orchestrator does Manual QA (real question, incremental rendering, tool chip, Stop, reload, *Konflikt*, screenshots vs the brand reference).

## Editable files
`app/frontend/src/app/shared/chat/**`; the mount lines in `features/case/case.page.{html,ts,scss,spec.ts}`; one provider line in `app/frontend/src/app/app.config.ts`. Nothing else (no `core/**`, other `shared/**`, `features/new-case/**`, theme, `package.json`, routes, proxy); if you need a change there, stop and report the exact change.

## Forbidden
Git writes; editing other files; skipped or focused tests; hex colours in `src/app/**`; English UI text; inventing API shapes; model text from the captures in fixtures; `innerHTML`/`bypassSecurityTrust*`; starting the app or `ng serve`; deleting files; reading `.env`.

## Parallel-run rules
Never start the app or `ng serve`; never delete files; no git writes. If `npm ci` or the build hits EBUSY/EPERM, stop and report.

## Handoff
Changed files; Red output; final Vitest counts + build output (no warnings) + Maven BUILD line; which capture each fixture copies the shape of; any change you need outside your files; contradictions between the ADRs, the PRD and the captures.
