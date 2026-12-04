# Brief hsdc-T05 — OpenRouter clients, preflight and real-API spike

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T05 · GitHub issue #10 |
| Worker | Claude Code subagent, Sonnet 5.5. Escalate (stop and report) if openai-java structured-output parsing does not work against OpenRouter — that is an ADR review trigger. |
| Runs in parallel with | **T03** (`persistence/**`, `sampledata/**`, `db/migration/**`, `application.yml`) and **T04** (`common/**`, `config/ConfigController*`). Do not touch their files. T04 creates `pl.course.copilot.common.ErrorCode`; until it exists, keep your own error codes as strings inside `llm` and note it for the orchestrator. |
| Shell | Bash (Git Bash). Maven: `./mvnw` inside `app/`. Repository root `d:\projects\jsystems-claude-code-2026-12`; use absolute paths. |

## Goal and observable outcome
The backend can call OpenRouter for real: a structured-output Chat Completion with an image parses into a Java record through openai-java; a Jev call through the Decisions API with the reduced photo as an asset returns typed answers. A **preflight** fails the Failsafe run (and application startup) when the key is missing or a configured model does not exist, naming it. Nothing in the repository mocks, stubs or records a model response.

## Specification (source of truth — read these)
`docs/ADR/002-llm-integration.md` §3.1 (clients table), §3.3 (Jev request/answer mapping, for the DTO shape), D-002-1, TAC-002-01, TAC-002-07; `docs/ADR/000-main-architecture.md` D-05, D-09, §7, TAC-01, TAC-02, TAC-05; `docs/ADR/008-testing-and-evaluation.md` §3.2 (amended 2026-12-04), §3.6; `app/AGENTS.md`.

## Facts already verified (research T01a — `docs/.agent-briefs/hsdc-T01a-backend-research.md` Q3–Q5 has sources and the official JSON examples)
- `com.openai:openai-java:4.117.0` is already a dependency. Build `OpenAIOkHttpClient.builder().apiKey(..).baseUrl("https://openrouter.ai/api/v1").maxRetries(1)` (ADR: SDK retry count 1). Structured output: `ChatCompletionCreateParams.builder()...responseFormat(MyRecord.class)` → `StructuredChatCompletionCreateParams<MyRecord>`; read the typed content from the choice message. Extra body fields: `putAdditionalBodyProperty("provider", JsonValue.from(Map.of("require_parameters", true)))`. Per-request timeout: `RequestOptions.builder().timeout(Duration)`. **The exact 4.117.0 signatures are UNVERIFIED** — check them in the jar (`./mvnw dependency:sources` or IDE-free: read the classes with `javap` from the local Maven repo) or Context7 `/openai/openai-java`, and record what you used.
- Decisions API: `POST https://openrouter.ai/api/alpha/decisions`, body `{model, state, questions, assets?, session_id?}`. Asset: `{"type":"image","format":"jpeg","data_base64":"<standard base64, no data: prefix>"}`, keyed by a reference string (use `img-<uuid>`) that must appear in a `state` string value, otherwise 400. Answers are discriminated by `type`: `noul` → `{"type":"noul","noul":0.96}`; `choice` → `{"type":"choice","choice":"key","probabilities":{...}}` (probabilities optional per the API; ADR-002 treats missing as invalid — that is T12's validator, not yours); `refusal`. Errors: `{"error":{"code":n,"message":"..."}}`. `usage.cost` is in the response.
- Models list: `GET https://openrouter.ai/api/v1/models` (LLMs, with `architecture.input_modalities`), `GET https://openrouter.ai/api/v1/models?output_modalities=decisions` (Jev).
- Preflight registration (ADR-008 §3.2 amended): `LauncherSessionListener` in `src/test/java/.../preflight/PreflightLauncherListener.java`, registered by the service file `src/test/resources/META-INF/services/org.junit.platform.launcher.LauncherSessionListener`; it acts only when the system property `app.preflight.enabled=true` (Failsafe already sets it in `app/backend/pom.xml`). An exception thrown in `launcherSessionOpened` fails the run before any test. Failsafe runs with one fork.

## Current state (from T02)
`AppProperties` (package `pl.course.copilot.config`) binds `app.openrouter.{base-url,decisions-url,api-key}`, `app.models.{image,agent,analytics}`, `app.models.{image,agent,chat,analytics}-reasoning-effort` (added by the orchestrator: low/medium/low/low), `app.jev.model`, `app.timeouts.*`. Read it first. `app.openrouter.api-key` is not yet validated — you add the startup failure. Test classes `*Test` run in Surefire (no network allowed), `*IT` in Failsafe (real network). The build fails if any test is skipped.

## What to build (package `pl.course.copilot.llm`)
1. `ModelRole` enum IMAGE, AGENT, CHAT, ANALYTICS → model id and reasoning effort from `AppProperties` (CHAT uses the agent model).
2. `client/OpenRouterChatClient`: one singleton `OpenAIClient`. Method `<T> StructuredResult<T> structured(ModelRole role, String systemPrompt, List<UserPart> userParts, Class<T> schema, Duration timeout)` where `UserPart` is text or a JPEG (`data:image/jpeg;base64,...`). It always sets `provider.require_parameters=true` when a response format or tools are used, **never** sets `temperature`, sends `reasoning_effort`. Expose a package-visible `buildParams(...)` so a unit test can assert TAC-002-01 on the built request without any network. Streaming/tools are T16's; do not build them.
3. `client/JevClient`: Spring `RestClient` (JDK request factory, connect timeout 5 s, read timeout = the remaining deadline), `Authorization: Bearer <key>`, typed request/response DTOs (`JevRequest`, `JevAsset`, `JevQuestion`, `JevResponse` with `Map<String, JevAnswer>` and `usage`). Retries once on 429/5xx/connection error if the deadline allows; never on 4xx.
4. `ModelCallLogger`: one log line per call (role, model id, stage/case id when given, latency ms, HTTP status, tokens, cost). Never the key, the Authorization header or base64. (Writing to `stage_runs` comes in T15.)
5. `preflight/PreflightCheck` (main code, used by tests and startup): (a) key present, else throw `PreflightException("OPENROUTER_API_KEY is not set ...")`; (b) every configured model id exists (image, agent, analytics in `/models`; Jev in `/models?output_modalities=decisions`), else the message names the property and the id (e.g. `JEV_MODEL 'typesafe/does-not-exist' not found in OpenRouter decisions models`); (c) the image model lists `image` in its input modalities; (d) one minimal real Chat Completions call and one Decisions call with a single `noul` question succeed.
6. Startup: a bean that runs `PreflightCheck` at startup and fails the application start on any failure. To avoid repeating the paid calls (d) in every Spring test context of the Failsafe JVM, a property `app.preflight.startup-live-calls` (default `true`) may skip only step (d) at startup; set it to `false` in Failsafe `systemPropertyVariables` **in the same `<systemPropertyVariables>` block** of `app/backend/pom.xml` (the only pom edit you may make), because the launcher listener already ran (d) once in that JVM. Steps (a)–(c) always run.
7. `PreflightLauncherListener` (test code) calls `PreflightCheck` with the real configuration (bind `AppProperties` from `application.yml` + env without starting the web app) when `app.preflight.enabled=true`.
8. **Surefire tests must never start a full application context** (that would now call the network). If T02 left a `contextLoads` test in a `*Test` class, rename it to `*IT` or delete it, and say which.

## Steps (failing tests first)
1. Write `PreflightIT` (Failsafe): `PreflightCheck` configured with `app.jev.model=typesafe/does-not-exist` throws and the message names `JEV_MODEL` and the id; with an unknown image model likewise; with an empty key it throws naming `OPENROUTER_API_KEY` without any network call. Run it first and record the failure (classes missing).
2. Unit test (Surefire) `OpenRouterChatClientRequestTest`: the built params for a structured call contain `provider.require_parameters=true` and no `temperature`; the image part is a `data:image/jpeg;base64,` URL (TAC-002-01).
3. ITs on real endpoints: `ChatStructuredOutputIT` — `phone-2.jpeg` from `assets/example-images/` (path relative to `app/backend`: `../../assets/example-images/phone-2.jpeg`), a neutral system prompt that asks for a JSON description with a small record schema (e.g. `{ String deviceSeen; boolean damageVisible; }`) and **does not tell the model what the photo shows**; assert it parses and `deviceSeen` is non-blank. `JevDecisionsIT` — one `noul` question about the attached photo asset (neutral wording, e.g. "The image shows an electronic device."), assert `answers` has the key with `type` `noul` and a value in [0,1], and `usage` present. `StartupWithoutKeyIT` — `SpringApplicationBuilder` with `app.openrouter.api-key=` (empty) fails to start and the root cause names `OPENROUTER_API_KEY`.
4. Implement until green. `./mvnw verify` green. Record counts (Surefire/Failsafe run/failures/errors/skipped) and the BUILD line.
5. **Captures for the orchestrator (documentation only, never committed under `src/`, never loaded by a test):** in your Handoff, paste one real Chat Completions structured response and one real Decisions API response: HTTP status, response headers **without** any credential/cookie, and the body verbatim (truncate any base64). Write them by logging the raw response once in a throwaway local run, then remove that code; record date, endpoint, model id and request shape.
6. TAC-002-07: after the verify run, search `app/backend/target/failsafe-reports` and `target/surefire-reports` output files for `sk-or-`, `Bearer ` and `/9j/` (JPEG base64 start); report the result (must be 0 hits).

## Editable files
`app/backend/src/main/java/pl/course/copilot/llm/**`, `app/backend/src/test/java/pl/course/copilot/llm/**` (incl. `preflight/PreflightLauncherListener.java`), `app/backend/src/test/resources/META-INF/services/org.junit.platform.launcher.LauncherSessionListener`, the `<systemPropertyVariables>` block of `app/backend/pom.xml`, and the generated `contextLoads` test class (rename/delete only). Not `application.yml` (ask the orchestrator in the Handoff if a key is missing), not `common/**`, not `config/**`.

## Forbidden
Git writes; WireMock/MockWebServer/fake clients/fixture JSON of model output; skipping tests or assumptions on a missing key; printing the key or env values; telling the model what a photo shows; editing T03/T04 files.

## Handoff (final message)
Changed files; Red output; final `./mvnw verify` counts + BUILD line + duration; the two verbatim captures; openai-java 4.117.0 signatures actually used; TAC-002-07 search result; cost of the run if visible (`usage.cost`); contradictions or missing properties.

## Parallel-run rules (added by the orchestrator before dispatch)
- Two other workers build the same module at the same time. **Every** Maven command you run must use your own build folder: `./mvnw -pl backend -Dbuild.dir=target-t05 ...` (for example `./mvnw -pl backend -Dbuild.dir=target-t05 verify`). Never build into `target/`; it belongs to the orchestrator's evidence run.
- Do **not** start the application (no `spring-boot:run`, no `java -jar`): port 8080 is shared. Replace the startup step with "not run — orchestrator runs it" in your Handoff. Startup and the evidence `verify` are done by the orchestrator on the combined tree (plan decision A-17).
- Your `verify` with `-Dbuild.dir` is Red/Green feedback only (plan decision A-06), but it must be green before you hand back.
- Do not delete files (deletion is blocked in this environment). If a file should go away, list it in the Handoff.

## Handoff captures (T05, 2026-12-04 09:18 UTC)
Real responses captured with `curl` (key from the environment, never printed; `Authorization` and `Set-Cookie` excluded). The base64 image is omitted here.

**1. Chat Completions, structured output** — `POST https://openrouter.ai/api/v1/chat/completions`; model `openai/gpt-6-luna`, `reasoning_effort` low, `provider.require_parameters` true, system + user (text + `data:image/jpeg;base64,…` of `phone-2.jpeg`), strict json_schema `{deviceSeen:string, damageVisible:boolean}`. `HTTP/1.1 200 OK`, `Content-Type: application/json`, `X-Generation-Id: gen-1796375880-AliLMBZQhmI5Eh6RWK6m`. Body (after leading whitespace lines):
```json
{"id":"gen-1796375880-AliLMBZQhmI5Eh6RWK6m","object":"chat.completion","created":1796375880,"model":"openai/gpt-6-luna","provider":"Azure","system_fingerprint":null,"service_tier":"default","choices":[{"index":0,"logprobs":null,"finish_reason":"stop","native_finish_reason":"completed","message":{"role":"assistant","content":"{\"deviceSeen\":\"…\",\"damageVisible\":false}","refusal":null,"reasoning":null}}],"usage":{"prompt_tokens":316,"completion_tokens":34,"total_tokens":350,"cost":0,"is_byok":true,"prompt_tokens_details":{"cached_tokens":0,"cache_write_tokens":0,"audio_tokens":0,"video_tokens":0},"cost_details":{"upstream_inference_cost":0.0000486,"upstream_inference_prompt_cost":0.0000316,"upstream_inference_completions_cost":0.000017},"completion_tokens_details":{"reasoning_tokens":0,"image_tokens":0,"audio_tokens":0}}}
```
(The `deviceSeen` text is elided on purpose: never reuse a photo description in prompts or tests.)

**2. Decisions API** — `POST https://openrouter.ai/api/alpha/decisions`; model `typesafe/jev-1.13`, `state` `["Customer case photo: img-0001"]`, `assets` `{"img-0001":{"type":"image","format":"jpeg","data_base64":"…"}}`, `questions` `{"q_device":{"type":"noul","instructions":"The image shows an electronic device."}}`. `HTTP/1.1 200 OK`, `X-Provider-Name: TypeSafe`. Body:
```json
{"model":"typesafe/jev-1.13-20260917","answers":{"q_device":{"type":"noul","noul":1}},"usage":{"input_tokens":819,"output_tokens":21,"cost":0,"is_byok":true,"cost_details":{"upstream_inference_cost":0.000034398,"upstream_inference_prompt_cost":0.000034398,"upstream_inference_completions_cost":0}},"id":"gen-dec-1796375882-kgbg2P4OBVKKAG6wivzN","provider":"TypeSafe"}
```
Findings: `usage.cost` is 0 for this BYOK key, the real cost is `usage.cost_details.upstream_inference_cost`. The `choice` answer shape was **not** captured (T12 captures it first).
