# Brief hsdc-T01a — Research: backend libraries

| | |
|---|---|
| Plan | [`docs/plans/hsdc-implementation-plan.md`](../plans/hsdc-implementation-plan.md), row T01a |
| Worker | OpenCode headless, `openrouter/openai/gpt-6-luna`, read-only (`opencode.jsonc`) |
| Runs in parallel with | T01b (frontend research), T01c (test tooling research). No shared files. |

## Goal
Produce verified, sourced facts that the backend implementation briefs (T02–T05, T12–T16) will rely on. You do not write code or edit files. Your only output is the report described under "Handoff".

## Context (read only these)
- `docs/ADR/000-main-architecture.md` §2 (versions), §7 (environment variables)
- `docs/ADR/001-backend-api.md` §3.1 (initialisation), §3.5 (configuration properties)
- `docs/ADR/002-llm-integration.md` §3.1 (clients), D-002-1
- `docs/ADR/004-persistence.md` §3.1, §3.2, D-004-1
Do not open anything under `course-materials/`.

## Documentation lookup order
1. Context7 MCP: `resolve-library-id`, then `query-docs` with one concept per query. Match the version pinned in ADR-000 §2.
2. Web fetch of the vendor's official page (Maven Central, GitHub README, docs.spring.io, openrouter.ai) only when Context7 has no answer.
Never answer from memory. A fact without a source is not a fact: mark it `UNVERIFIED`.

## Questions (answer every one)
1. **Spring Initializr for Boot 4.2.0:** the exact dependency ids for Spring Web (MVC), Validation, JDBC, Flyway, SQLite (is there an Initializr id, or must `org.xerial:sqlite-jdbc` be added by hand?), Actuator, Configuration Processor. The exact `curl`/URL form of `https://start.spring.io/starter.zip` parameters (type=maven-project, javaVersion=25, bootVersion, groupId, artifactId, packageName, dependencies). Does Boot 4.2 manage `org.xerial:sqlite-jdbc` and `flyway-core` versions, and is `flyway-database-*` needed for SQLite in Flyway 12?
2. **Virtual threads and SSE in Boot 4.2:** the property to enable virtual threads; how `SseEmitter` timeouts are configured (`spring.mvc.async.request-timeout`); any Boot 4 change to the Jackson used by MVC (Jackson 3, package `tools.jackson`), and how a project that also uses Jackson 2 (`com.fasterxml.jackson`, brought by openai-java) should handle both.
3. **openai-java 4.117.0:** Maven coordinates; how to build an `OpenAIClient` with a custom `baseUrl` (`https://openrouter.ai/api/v1`) and API key; structured outputs: `ChatCompletionCreateParams.builder().responseFormat(Class<T>)` (or the JSON-schema form), how the result is read (`StructuredChatCompletion`); how to add arbitrary body fields (`putAdditionalBodyProperty`, e.g. `provider: {require_parameters: true}`); how to send an image as a data URL (`ChatCompletionContentPartImage`); streaming with `createStreaming` and `ChatCompletionAccumulator`; tool calls (function tools) with streaming; per-request timeout and disabling the SDK's automatic retries (`maxRetries(0)`).
4. **RestClient in Spring Framework 7.1:** building a `RestClient` on the JDK `HttpClient` (`JdkClientHttpRequestFactory`) with connect and read timeouts — used for the OpenRouter Decisions API, which openai-java does not cover.
5. **OpenRouter Decisions API (alpha):** from `https://openrouter.ai/docs/guides/features/decisions.md`, `decisions-schema.md`, `community/jev.md` and `community/multimodal-decisions.md`: the endpoint path and method, request body fields (model, `state`, `assets`, the decision/question schema), how an image asset is attached and referenced, response body shape (judgment values and probabilities), error format. Copy the official request and response examples verbatim with their URL.
6. **Flyway 12.11 Java migrations on SQLite:** base class (`BaseJavaMigration`), package `db.migration`, mixing SQL and Java migrations, how a Java migration gets a `Connection` and runs batched inserts; transaction behaviour on SQLite.
7. **sqlite-jdbc 3.53:** opening a read-only connection (`SQLiteConfig.setReadOnly(true)`, `open_mode`, or `?mode=ro` in the URL), `PRAGMA query_only`, enabling WAL (`journal_mode=WAL`) and `busy_timeout` through `SQLiteConfig` or `SQLiteDataSource`; using two `HikariDataSource` pools (writer max 1, readers max 4) on one file.
8. **TwelveMonkeys 3.15.3:** Maven coordinates for `imageio-jpeg` and `imageio-webp`; whether WebP writing is supported (we only need reading); how plug-ins are registered in a Spring Boot fat jar (`ImageIO.scanForPlugins()`, the `imageio-*` servlet context listener is not relevant).

## Handoff (your final answer, Markdown)
For every question: `### Qn`, then bullet facts. Each fact ends with `[source: <URL or Context7 ID + query>]`. Then a section `### Context7 IDs` listing every library ID you resolved, with the library name and the version it covers. Then `### Contradictions with the ADRs` listing anything that contradicts ADR-000 §2 versions or ADR-001/002/004 assumptions. Keep code snippets short (≤ 20 lines each) and copied from the source, not invented.

## Forbidden
Editing or creating files; running shell commands; reading `.env`; opening `course-materials/`; inventing API names, versions or Context7 IDs.
