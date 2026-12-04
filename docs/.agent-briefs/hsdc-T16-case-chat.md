# Brief hsdc-T16 — Case chat (streamed, read-only tools)

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T16 |
| Worker | Claude Code subagent, Sonnet 5.5. Escalate (stop and report) on streaming or virtual-thread defects you cannot explain. |
| Runs in parallel with | possibly frontend workers (T18/T19). Touch only your files. |
| Shell | Bash (Git Bash). Maven: `./mvnw` inside `app/`. Repository root `d:\projects\jsystems-claude-code-2026-12`; absolute paths. Use `curl.exe -N` for streams. |

## Goal and observable outcome
`POST /api/cases/{id}/messages` streams the agent's Polish reply as SSE (`tool`, `delta`, `message`, `error`) with the whole case as context and three read-only, case-scoped tools; the user message and the reply are saved; a client abort saves the partial reply as `stopped`; a model failure saves it as `failed` with the `error` event; a number that differs from a rule value appends the system note to the saved reply.

## Specification (source of truth)
`docs/ADR/002-llm-integration.md` **§3.7**, §3.5 (chat part), §3.1 (client rules: `require_parameters` with tools, no `temperature`, `reasoning_effort` from `app.models.chat-reasoning-effort`), §7 "Chat tool loop", §8 rows "Chat streaming and tools", "Stop", TAC-002-01, TAC-002-06, TAC-002-07. `docs/ADR/001-backend-api.md` §4 SSE event table (`delta`, `tool`, `message`, `error`), **§5 `POST /api/cases/{id}/messages`**, chat limits and timeouts in §3. `docs/ADR/000-main-architecture.md` §9 chat sequence, the `sampledata` row of the module table (product-card loader and search) and the `ProductCard` data structure. `docs/PRD.md` §11.7, §11.8, AC-33…AC-36, AC-41. Use Context7 for the openai-java streaming API (`createStreaming`, `ChatCompletionAccumulator`, tool calls in chunks) matched to the version in `app/backend/pom.xml`.

## Existing code (committed — read, do not edit unless listed as editable)
- `llm/client/OpenRouterChatClient` (one singleton `OpenAIClient`; structured calls only so far), `ModelCallLogger`, `llm/ModelRole.CHAT`, `config/AppProperties` (`limits().chatMessageMax()`, `timeouts().chatFirstToken()/chatTotal()`, `models().chatReasoningEffort()`, `sampleData().dir()`).
- `llm/prompt/PromptLibrary`: `fill(PromptId.CHAT, Map.of("policy", library.policy(type)))`. The prompt already names the three tools and contains the exact off-topic sentence.
- `llm/agent/DossierBuilder.build(AgentCaseInput)` — the same dossier as stage AGENT (AC-34). See "Notes from T15" below for how to rebuild `AgentCaseInput` from a stored case.
- `llm/guard/NumberGuard.check(text, rules, businessDate)` → `List<NumberMismatch>`.
- `cases/persistence/ChatMessageRepository` (`append`, `finish(messageId, content, status, firstTokenMs)`, `updateStatus`, `list`), `MessageRole`, `MessageKind`, `MessageStatus`; `CaseRepository.find`; `common/CaseStatus`, `ApiException`, `ErrorCode`.
- `sampledata/SampleDataRepository` (`findOrder`, `findCustomerHistory(customerId)`), `OrderLookupService.summary(orderId)`; `rules/KnownIssueCatalogue` already reads the cards from `<app.sample-data.dir>/kb`.

## Design (fixed)
- `llm/client/OpenRouterChatClient`: **additive only** — one new method that opens a streamed Chat Completions request for a `ModelRole` with messages and optional tools, the per-request timeout, `reasoning_effort`, `provider.require_parameters=true` when tools are present, never `temperature`, and logs one `ModelCallLogger` line when the stream ends (latency, tokens if present, cost as received). Do not change existing methods.
- `sampledata/ProductCards` (+ `ProductCard` record): loads the 12 `kb/*.md` cards at startup from `<app.sample-data.dir>/kb` (missing folder fails startup); `search(query)` = case-insensitive token scoring over card sections, top 3 sections with file names (ADR-002 §3.7).
- Package `pl.course.copilot.chat`:
  - `ChatTools`: `get_case_order()`, `get_customer_history()`, `search_product_cards(query: 1–200 chars)`; tool definitions with JSON schemas; **no tool takes a customer or order identifier** — the case id is bound by the service, the customer is resolved from the case's order (TAC-002-06); arguments validated by code (bad arguments → a tool result text with the error, not an exception). Results as compact Polish text or JSON. Polish labels for the `tool` event ("Sprawdzam zamówienie", "Sprawdzam historię klienta", "Przeszukuję karty produktów").
  - `CaseChatService.reply(caseId, content, sink)`: context = system prompt, dossier, first message, every earlier chat message in order (AC-34), then the new user message. Save the user message first, then an assistant message row in status streaming/pending; the hand-written loop of ADR-002 §3.7 (stream → accumulate → `delta` events → on tool calls: one `tool` event per call, execute, append results, stream again; max 4 tool rounds, then one request without tools). Measure and log first-token latency (target 5 s, `chatFirstToken`), hard limit `chatTotal` (60 s). Finish: `NumberGuard` over the full text against the case's rule results; each mismatch appends "Uwaga: wartość {x} różni się od wyniku reguły {Rn} ({y})." as a separate final line of the saved content; save with status `complete`, then send `message` {messageId, status}. A failed `send()` (client abort) closes the model stream and saves the partial text as `stopped`. A model error → `error` event "Nie udało się uzyskać odpowiedzi", saved as `failed`.
  - `ChatController`: `POST /api/cases/{id}/messages` JSON `{content}` → `text/event-stream` (`SseEmitter`, run on the virtual-thread executor like T15). 404 "Nie znaleziono sprawy"; 400 "Wiadomość nie może być pusta" / "Wiadomość może mieć maksymalnie 2000 znaków" (exact, AC-36); 409 "Sprawa jest w trakcie przetwarzania" while `PROCESSING`; 409 "Poczekaj na zakończenie odpowiedzi" while another reply of the same case is streaming (in-memory per-case guard, released in `finally`). Allowed in every other status, including `CLOSED` (AC-41).

## Steps (failing tests first; ITs on real endpoints, nothing mocked)
1. Red — unit (Surefire): `ChatToolsDefinitionTest` (no tool parameter named or describing a customer/order id; `search_product_cards` query 1–200 enforced), `ProductCardsTest` (12 cards loaded from the real kb folder; a query for a known-issue phrase returns that card first), number-note formatting.
2. Red — integration (Failsafe, real model, real SQLite): build a case through the real T15 submission (a complaint on a real order whose customer has history — find it by SQL and record the query), then `ChatIT`: "Jakie wcześniejsze reklamacje miał ten klient?" → a `tool` event `get_customer_history` and first `delta` ≤ 10 s, a `message` event, user + assistant messages saved in order; off-topic question ("Jaka jest jutro pogoda w Krakowie?") → reply contains "Mogę pomóc tylko w sprawach zwrotów i reklamacji tej sprawy."; `ChatStopIT` → close the stream after the first `delta` → saved reply `stopped` with non-empty partial text; validation: empty and 2001 chars → 400 texts; concurrent second message → 409 text; `ChatToolsIT` on real rows: history contains only the case customer's entries (compare with a direct SQL query).
3. Record the Red output. Implement. Green.
4. `./mvnw -pl backend -Dbuild.dir=target-t16 verify` from `app/` green; record counts, first-token latencies and tool rounds from the logs.
5. Do not start the app; give the orchestrator a ready `curl.exe -N` command for a chat message on a case id you created (and the SQL that found the order).

## Editable files
`app/backend/src/main/java/pl/course/copilot/chat/**`, `.../sampledata/ProductCard.java`, `.../sampledata/ProductCards.java`, the additive method in `.../llm/client/OpenRouterChatClient.java`, and tests under `app/backend/src/test/java/pl/course/copilot/{chat,sampledata}/**`. Nothing else; if an existing class needs another change, stop and report it with the exact change.

## Forbidden
Git writes; editing other packages, `application.yml`, `pom.xml`, prompts or policies; mocking, stubbing or recording any LLM/Jev response; skipped tests; reading `.env`; telling a model what a photo shows; generating images; starting the app; deleting files.

## Parallel-run rules
Always `-Dbuild.dir=target-t16`; never start the app; never delete files; no git writes. If the shared tree does not compile because of another worker, wait and retry, or verify in an isolated copy (`git archive HEAD` into the scratchpad + your files) and say so.

## Handoff
Changed files; Red output; final Surefire/Failsafe counts + BUILD line; one recorded SSE transcript of the history question (event names and data); the off-topic reply; the stopped message row; first-token latencies; the `curl.exe -N` command; any change you need outside your files; contradictions.

## Notes from T15 (orchestrator, before dispatch)
- `cases/pipeline/CasePipeline` builds `AgentCaseInput` in private methods; do not edit it. Build the chat dossier in `chat/` from the stored case: `CaseRepository.find(id)` → `CaseRecord` (`form()` JSON → `CaseSubmissionForm` with the injected `JsonMapper`, `caseType()`, `reasonCategory()`, `orderVerification()`, `orderId()`, `imageDescription()`, `rules()`, `judgments()` — null after a JEV failure, use `List.of()` —, `proposal()`, `businessDate()`), `OrderLookupService.summary(orderId)` for the order, and `SampleDataRepository.findCustomerHistory(customerId, caseId)` (new overload that leaves the case itself out). Read `CasePipeline.run` for the exact `AgentCaseInput` constructor call.
- `get_customer_history` uses the same overload, so the case under discussion is not listed as its own history.
- The `FIRST` message exists only when AGENT completed; a `FAILED` case may have none — the chat still works without it.
- `NumberGuard` now always accepts the policy constants 14 dni and 24 miesiące (ADR-002 §3.5, 2026-12-04).
- Real latencies on 2026-12-04: AGENT 12–13 s, IMAGE ~5 s, JEV ~0.3 s. The chat role uses the agent model id.
