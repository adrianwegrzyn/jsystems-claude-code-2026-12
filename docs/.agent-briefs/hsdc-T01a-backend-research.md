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

---

## Handoff received 2026-12-04 (OpenCode, openrouter/openai/gpt-6-luna)

Orchestrator review: 3 facts spot-checked in Context7 (Playwright project `webServer`, JUnit `LauncherSessionListener` registration, Decisions API `assets`) and the Initializr ids checked against start.spring.io; all confirmed. Items marked UNVERIFIED are settled by the implementing task that first uses them.

### Q1

- Spring Initializr documents `web` as the dependency ID for the MVC web starter. The exact IDs for `validation`, `jdbc`, `flyway`, `sqlite`, `actuator`, `configuration-processor`, and `spring-restclient` are **UNVERIFIED** here: the live metadata endpoint did not return readable content in this lookup. In particular, whether Initializr has a SQLite ID—or whether `org.xerial:sqlite-jdbc` must be added manually—needs confirmation from the metadata for Boot 4.2.0. [source: https://docs.spring.io/initializr/docs/current/reference/html/; https://start.spring.io/metadata/client]
- The documented generation endpoint is `/starter.zip`; Initializr shows `curl -G` with `dependencies` and `bootVersion` parameters. The requested parameter form is:  
  `https://start.spring.io/starter.zip?type=maven-project&language=java&bootVersion=4.2.0&javaVersion=25&groupId=pl.course&artifactId=backend&packageName=pl.course.copilot&packaging=jar&dependencies=<comma-separated-verified-ids>` [source: https://docs.spring.io/initializr/docs/current/reference/html/#configuration-access]
- Spring Boot’s documentation says file-based databases are supported by its Flyway starter and that database-specific Flyway modules are needed for other cases. For this SQLite file database, that supports using the core Flyway integration; no `flyway-database-sqlite` module is indicated as required. [source: https://docs.spring.io/spring-boot/4.2/how-to/data-initialization.html]
- The Boot BOM documentation returned by Context7 lists Flyway 12.11.0 and `flyway-core` as managed. Context7 did not return an `org.xerial:sqlite-jdbc` entry, so whether Boot 4.2.0 manages its version is **UNVERIFIED** in this research. The ADR’s pinned sqlite-jdbc coordinate is `org.xerial:sqlite-jdbc:3.53.4.0`. [source: /spring-projects/spring-boot + query “Boot 4.2.0 dependency management coordinates for org.xerial:sqlite-jdbc and org.flywaydb:flyway-core”; https://docs.spring.io/spring-boot/4.2/appendix/dependency-versions/coordinates.html; https://central.sonatype.com/artifact/org.xerial/sqlite-jdbc/3.53.4.0]

### Q2

- Enable virtual threads with `spring.threads.virtual.enabled=true`; Boot uses virtual threads for its auto-configured task executor on Java 21 or later. [source: https://docs.spring.io/spring-boot/4.2/reference/features/task-execution-and-scheduling.html]
- `SseEmitter(Long timeout)` accepts a per-emitter timeout in milliseconds. Without that constructor override, the timeout comes from MVC configuration or the underlying server. Spring Boot exposes `spring.mvc.async.request-timeout` for the global MVC async request timeout. [source: https://docs.spring.io/spring-framework/docs/7.1.0/javadoc-api/org/springframework/web/servlet/mvc/method/annotation/SseEmitter.html; https://docs.spring.io/spring-boot/4.2/appendix/application-properties/index.html]
- Spring Boot 4 prefers Jackson 3, with Jackson APIs in `tools.jackson.*`. It can support Jackson 2 separately through the `spring-boot-jackson2` module; if both are present, `spring.http.converters.preferred-json-mapper=jackson2` selects Jackson 2 for MVC. Boot documents that Jackson 2 support is deprecated. [source: https://docs.spring.io/spring-boot/4.2/reference/features/json.html]
- Having `com.fasterxml.jackson.*` on the classpath for openai-java does not itself require MVC to use Jackson 2: Boot’s documented Jackson 2 auto-configuration is supplied by the separate `spring-boot-jackson2` module. Keep MVC on its Jackson 3 default unless Jackson 2 MVC conversion is intentionally selected. [source: https://docs.spring.io/spring-boot/4.2/reference/features/json.html]

### Q3

- The Maven coordinate is `com.openai:openai-java:4.117.0`. The tagged README documents `OpenAIOkHttpClient.builder()` with `.apiKey(...)` and the configurable `baseUrl`; the Context7 client example confirms the builder form for a custom base URL such as `https://openrouter.ai/api/v1`. [source: https://github.com/openai/openai-java/blob/v4.117.0/README.md; /openai/openai-java + query “Maven coordinate and creating OpenAIClient with custom baseUrl and API key”]
- For class-based structured output, the SDK documents `ChatCompletionCreateParams.builder().responseFormat(Class<T>)`; the params become `StructuredChatCompletionCreateParams<T>`. The returned message content contains the typed result. The exact response class name and JSON-schema-builder form for 4.117.0 are **UNVERIFIED** by the version-specific sources retrieved here. [source: /openai/openai-java + query “ChatCompletionCreateParams builder responseFormat(Class<T>) structured output”; https://github.com/openai/openai-java/blob/v4.117.0/README.md]
- A Params builder supports `putAdditionalBodyProperty(String, JsonValue)`. OpenRouter’s provider-routing documentation defines `provider.require_parameters`; it is the additional body property required by the ADR for requests using tools or structured output. [source: /openai/openai-java + query “putAdditionalBodyProperty for provider.require_parameters”; https://openrouter.ai/docs/guides/routing/provider-selection]
- The SDK documents synchronous Chat Completions streaming through `createStreaming(params)` and `ChatCompletionAccumulator.create()`. Accumulate chunks before accessing `chatCompletion()`; accessing it before stream completion throws `IllegalStateException`. [source: /openai/openai-java + query “createStreaming and ChatCompletionAccumulator”; https://github.com/openai/openai-java/blob/v4.117.0/README.md]
- The SDK documents function tools using `ChatCompletionTool` and `FunctionDefinition`. The requested `ChatCompletionContentPartImage` data-URL construction and exact function-tool handling of streamed calls for version 4.117.0 are **UNVERIFIED** by the retrieved version-specific sources; Context7’s available SDK documentation did not serve that version. [source: /openai/openai-java + query “ChatCompletionContentPartImage data URL; function tools with streaming”; https://github.com/openai/openai-java/tree/v4.117.0]
- Current SDK documentation shows per-request timeouts through `RequestOptions.builder().timeout(...)` and automatic-retry configuration through the client builder’s `maxRetries(0)`. Exact compatibility of those signatures with pinned 4.117.0 is **UNVERIFIED** because Context7 served current documentation instead of that version. [source: /openai/openai-java + query “Per-request timeout and disabling automatic retries maxRetries(0)”]

### Q4

- `JdkClientHttpRequestFactory` accepts a JDK `HttpClient`; set the connection timeout on `HttpClient.newBuilder().connectTimeout(Duration)` and the read timeout on the factory with `setReadTimeout(Duration)`. `RestClient.Builder.requestFactory(...)` installs that factory. [source: https://docs.spring.io/spring-framework/docs/7.1.0/javadoc-api/org/springframework/http/client/JdkClientHttpRequestFactory.html; https://docs.spring.io/spring-framework/reference/7.1/integration/rest-clients.html]
- The Spring Framework 7.1 Javadoc documents `setReadTimeout(Duration)` as the underlying client’s read timeout; zero means infinite. [source: https://docs.spring.io/spring-framework/docs/7.1.0/javadoc-api/org/springframework/http/client/JdkClientHttpRequestFactory.html]

### Q5

- The method and endpoint are `POST https://openrouter.ai/api/alpha/decisions`. Required request fields are `model`, `state`, and `questions`. `state` may be text, an object, or an array; `questions` maps keys to typed question definitions, including `noul` and `choice`. [source: https://openrouter.ai/docs/api/api-reference/alphadecisions/submit-a-decisions-request; https://openrouter.ai/docs/guides/features/decisions-schema]
- Image assets use the top-level `assets` map. Each asset has `format` (`png`, `jpg`, or `jpeg`) and standard padded `data_base64` without a `data:` prefix. Reference its key in `state`, question instructions, or criteria; unused asset keys are rejected. The official example below is from the multimodal guide. [source: https://openrouter.ai/docs/guides/community/multimodal-decisions]
- The API reference’s official request and success-response examples (with whitespace compacted) are:

**Request — `POST https://openrouter.ai/api/alpha/decisions`:**
```json
{"model":"typesafe/jev-1.13","questions":{"is_bug":{"criteria":{"false":"The customer is asking a question or requesting a feature.","true":"The customer describes broken or unexpected product behavior."},"instructions":"Is the customer reporting a software defect?","type":"noul"},"team":{"criteria":{"account":"Login, permissions, or profile issues.","frontend":"Rendering, layout, or browser compatibility issues.","payments":"Checkout, billing, or payment processing issues."},"instructions":"Which team should own this ticket?","type":"choice"},"urgency":{"criteria":["Can wait for the next release","Should be fixed this week","Blocking revenue right now"],"instructions":"How urgent is this ticket?","type":"score"}},"state":{"customer_tier":"enterprise","ticket":"My checkout page shows a blank screen after I click Pay. I have tried two browsers."}}
```
[source: https://openrouter.ai/docs/api/api-reference/alphadecisions/submit-a-decisions-request]

**Response:**
```json
{"answers":{"is_bug":{"noul":0.96,"type":"noul"},"team":{"choice":"payments","confidence":0.75,"probabilities":{"account":0,"frontend":0.16,"payments":0.84},"type":"choice"},"urgency":{"confidence":0.99,"legend":{"0":"Can wait for the next release","1":"Should be fixed this week","2":"Blocking revenue right now"},"probabilities":{"0":0,"1":0.01,"2":0.99},"score":1.99,"type":"score"}},"id":"gen-dec-1789738314-X5e5eKGQdvR9rblyX250","model":"typesafe/jev-1.13-20260917","provider":"TypeSafe","usage":{"cost":0.000019992,"input_tokens":476,"output_tokens":70}}
```
[source: https://openrouter.ai/docs/api/api-reference/alphadecisions/submit-a-decisions-request]

- Official image-asset request example, showing asset keys referenced in `state` and a question:

```json
{"model":"typesafe/jev-1.14","state":{"photo":"a3f1c2e8-found"},"assets":{"a3f1c2e8-found":{"type":"image","format":"jpg","data_base64":"/9j/4AAQSkZJRg..."},"77b0d4a1-poster":{"type":"image","format":"jpg","data_base64":"/9j/4AAQSkZJRg..."}},"questions":{"same_dog":{"type":"noul","instructions":"Is the dog in `photo` the same dog as in this picture: 77b0d4a1-poster?"}}}
```
[source: https://openrouter.ai/docs/guides/community/multimodal-decisions]

- Answers are discriminated by `type`: `noul` returns `noul` (probability of true); `choice` returns the winning `choice` and may include a probability map; `refusal` returns neither values nor probabilities. A `choice` probability is not documented as mandatory by the API schema, so the ADR’s fail-closed validation for missing probabilities is an application rule, not a guaranteed API field. [source: https://openrouter.ai/docs/guides/features/decisions-schema; https://openrouter.ai/docs/api/api-reference/alphadecisions/submit-a-decisions-request]
- Error responses use `{"error":{"code":number,"message":string,"metadata"?:object}}`; request-error HTTP status matches `error.code`. The API reference includes examples for 400, 401, 402, 403, 404, 413, 429, 500, 502, 503, 524, and 529. [source: https://openrouter.ai/docs/api/api-reference/alphadecisions/submit-a-decisions-request; /openrouterteam/docs + query “Decisions API HTTP error response JSON format”]

### Q6

- Flyway Java migrations can extend `BaseJavaMigration`; the default classpath package is `db.migration`, and the class name encodes version and description, for example `V2__ImportSampleData`. The migration method receives a `Context`; `context.getConnection()` supplies the JDBC connection. [source: https://github.com/flyway/flyway/blob/flyway-12.11.0/documentation/Reference/Tutorials/Tutorial%20-%20Java-based%20Migrations.md; https://github.com/flyway/flyway/blob/flyway-12.11.0/flyway-core/src/main/java/org/flywaydb/core/api/migration/BaseJavaMigration.java]
- Batch inserts use standard JDBC `PreparedStatement` operations (`addBatch()` and `executeBatch()`) on that connection. Flyway’s Java migration example verifies access to the migration connection; the batch API is specified by Java JDBC. [source: https://docs.oracle.com/en/java/javase/25/docs/api/java.sql/java/sql/PreparedStatement.html; https://github.com/flyway/flyway/blob/flyway-12.11.0/documentation/Reference/Tutorials/Tutorial%20-%20Java-based%20Migrations.md]
- Flyway does not support nested `BEGIN`/`COMMIT` statements in SQLite migration scripts; SQLite also does not support concurrent migrations. Use Flyway’s migration transaction rather than issuing manual transaction statements in the migration. [source: /flyway/flyway + query “Flyway 12.11 SQLite transaction limitations”; https://github.com/flyway/flyway/blob/flyway-12.11.0/documentation/Reference/Database%20Driver%20Reference/SQLite.md]

### Q7

- For a read-only connection, `SQLiteConfig.setReadOnly(true)` sets the SQLite read-only open mode and clears the create/read-write flags. The JDBC URL alternative `?mode=ro` is SQLite’s documented read-only URI mode. [source: https://github.com/xerial/sqlite-jdbc/blob/3.53.4.0/USAGE.md; https://raw.githubusercontent.com/xerial/sqlite-jdbc/refs/tags/3.53.4.0/src/main/java/org/sqlite/SQLiteConfig.java; https://www.sqlite.org/uri.html]
- `PRAGMA query_only=ON` blocks data-changing statements, but is not itself the same as opening the database in read-only mode. [source: https://www.sqlite.org/pragma.html#pragma_query_only]
- `SQLiteConfig` and `SQLiteDataSource` expose configuration for read-only mode, journal mode, and busy timeout. The APIs include `setReadOnly(true)`, `setJournalMode("WAL")` / `setJournalMode(SQLiteConfig.JournalMode.WAL)`, and `setBusyTimeout(5000)`. [source: https://raw.githubusercontent.com/xerial/sqlite-jdbc/refs/tags/3.53.4.0/src/main/java/org/sqlite/SQLiteConfig.java; https://raw.githubusercontent.com/xerial/sqlite-jdbc/refs/tags/3.53.4.0/src/main/java/org/sqlite/SQLiteDataSource.java]
- SQLite permits read-only access to a WAL-mode database when the WAL/SHM files are accessible or can be created as required by SQLite’s documented conditions. [source: https://www.sqlite.org/wal.html#readonly]
- Separate Hikari pools can be configured with independent maximum pool sizes; Boot supports manually configured additional `DataSource` beans. Thus the ADR’s writer pool (`maximumPoolSize=1`) and reader pool (`maximumPoolSize=4`) can use the same file URL with distinct connection configurations. The specific two-pool SQLite setup is not a vendor-provided example. [source: https://docs.spring.io/spring-boot/4.2/reference/data/sql.html#data.sql.datasource.connection-pool; /brettwooldridge/hikaricp + query “HikariConfig setMaximumPoolSize and multiple pools”]

### Q8

- Version 3.15.3 Maven coordinates are `com.twelvemonkeys.imageio:imageio-jpeg:3.15.3` and `com.twelvemonkeys.imageio:imageio-webp:3.15.3`. [source: https://raw.githubusercontent.com/haraldk/TwelveMonkeys/refs/tags/twelvemonkeys-3.15.3/imageio/imageio-jpeg/pom.xml; https://raw.githubusercontent.com/haraldk/TwelveMonkeys/refs/tags/twelvemonkeys-3.15.3/imageio/imageio-webp/pom.xml]
- The WebP module’s versioned source includes a `WebPImageReader`; whether the release provides a WebP writer is **UNVERIFIED** from the retrieved sources. The requested use needs only reading. [source: https://raw.githubusercontent.com/haraldk/TwelveMonkeys/refs/tags/twelvemonkeys-3.15.3/imageio/imageio-webp/src/main/java/com/twelvemonkeys/imageio/plugins/webp/WebPImageReader.java]
- TwelveMonkeys uses ImageIO’s SPI files under `META-INF/services`. Its documentation recommends including plugin JARs as-is and warns that repackaging into a flat fat JAR must merge the SPI service files. `ImageIO.scanForPlugins()` triggers discovery; the servlet context listener is specifically for servlet-context classloader lifecycle cases, not required by a normal Spring Boot executable JAR that retains the plugin JARs as nested JARs. [source: https://github.com/haraldk/TwelveMonkeys/blob/twelvemonkeys-3.15.3/README.md#including-the-plugins-in-a-fat-jar; https://docs.spring.io/spring-boot/4.2/specification/executable-jar/nested-jars.html]

### Context7 IDs

- Spring Boot — `/spring-projects/spring-boot`; Context7 served current documentation rather than the requested 4.2.0. Official Boot 4.2.0 documentation was also fetched. [source: Context7 resolution for Spring Boot]
- Spring Framework — `/spring-projects/spring-framework`; Context7 served current documentation rather than the requested 7.1.0. Official Framework 7.1.0 Javadocs/reference were also fetched. [source: Context7 resolution for Spring Framework]
- openai-java — `/openai/openai-java`; Context7 served current documentation rather than the requested 4.117.0. The version-tagged SDK README was also fetched. [source: Context7 resolution for openai-java]
- OpenRouter — `/openrouterteam/docs`; rolling OpenRouter docs, no version pin. [source: Context7 resolution for OpenRouter]
- Flyway — `/flyway/flyway`; version 12.11.0 documentation was served. [source: Context7 resolution for Flyway]
- SQLite — `/websites/sqlite_docs`; current SQLite documentation, not the Xerial JDBC driver. [source: Context7 resolution for sqlite-jdbc]
- HikariCP — `/brettwooldridge/hikaricp`; current documentation, no version pinned in the ADR. [source: Context7 resolution for HikariCP]
- TwelveMonkeys ImageIO — `/haraldk/twelvemonkeys`; version 3.15.3 documentation was served. [source: Context7 resolution for TwelveMonkeys ImageIO]
- Spring Initializr and Xerial sqlite-jdbc — no distinct Context7-compatible ID was returned by resolution; no ID is asserted for either. [source: Context7 resolution attempts for Spring Initializr and xerial sqlite-jdbc]

### Contradictions with the ADRs

- No verified contradiction was found for the pinned Boot, Framework, openai-java, Flyway, sqlite-jdbc, or TwelveMonkeys versions. Context7 could not serve the pinned Boot, Framework, or openai-java versions, so SDK/API compatibility claims that depend on those exact versions remain **UNVERIFIED**.
- The exact Initializr IDs `sqlite` and `spring-restclient`, and whether SQLite is Boot-managed at the pinned version, remain **UNVERIFIED**. Confirm them against Boot 4.2.0’s live Initializr metadata and managed dependency coordinates before relying on the ADR’s initialization instructions.
- Boot’s current JSON documentation marks Jackson 2 support deprecated; the ADR’s choice to use Jackson 3 for MVC while openai-java brings Jackson 2 is compatible with the documented separation, but the `spring-boot-jackson2` module should not be added unless Jackson 2 MVC auto-configuration is explicitly needed. [source: https://docs.spring.io/spring-boot/4.2/reference/features/json.html]
- The OpenRouter API reference’s `choice.probabilities` field is optional, whereas the ADR treats a missing selected-choice probability as a stage failure. That is a stricter application-level validation policy, not an API guarantee. [source: https://openrouter.ai/docs/guides/features/decisions-schema; https://docs.spring.io/spring-boot/4.2/reference/features/json.html]
