# Brief hsdc-T01c — Research: test tooling

| | |
|---|---|
| Plan | [`docs/plans/hsdc-implementation-plan.md`](../plans/hsdc-implementation-plan.md), row T01c (also decides contradiction A-08) |
| Worker | OpenCode headless, `openrouter/openai/gpt-6-luna`, read-only (`opencode.jsonc`) |
| Runs in parallel with | T01a (backend research), T01b (frontend research). No shared files. |

## Goal
Produce verified, sourced facts for the single verification command `.\mvnw verify` (ADR-008 §3.1), the preflight (§3.2) and the Playwright E2E harness (§3.4). You do not write code or edit files.

## Context (read only these)
- `docs/ADR/008-testing-and-evaluation.md` (all of it)
- `docs/ADR/000-main-architecture.md` D-09
- `app/AGENTS.md`
- `docs/plans/hsdc-implementation-plan.md` §8, row A-08
Do not open anything under `course-materials/`.

## Documentation lookup order
1. Context7 MCP (`resolve-library-id`, then `query-docs`, one concept per query), matched to: Maven Surefire/Failsafe 3.5.x, JUnit 6 (Jupiter + Platform), exec-maven-plugin 3.x, Playwright Test 1.65, Vitest 5.1.
2. Official web pages (maven.apache.org, docs.junit.org, playwright.dev) only when Context7 has no answer.
Never answer from memory. A fact without a source is marked `UNVERIFIED`.

## Questions (answer every one)
1. **Preflight before integration tests:** how to register a JUnit Platform `LauncherSessionListener` only for the Failsafe run (ServiceLoader file `META-INF/services/org.junit.platform.launcher.LauncherSessionListener` in test resources vs. a configuration parameter / system property); whether a listener throwing in `launcherSessionOpened` fails the Failsafe run; alternative: a Failsafe `<dependenciesToScan>`/ordering approach or `junit.platform.launcher.interceptors.enabled`. Recommend one mechanism that runs exactly once before all ITs, and fails the build with a message.
2. **Failing on skipped/aborted tests:** can Surefire/Failsafe fail when tests are skipped (`failIfNoTests`, `failIfNoSpecifiedTests`, any "skipped is failure" option)? JUnit 6: is there a configuration to treat aborted (assumption failure) tests as failures, or must a `TestExecutionListener` count them and fail? Same for Vitest (fail on `.skip`/`.only`?) and Playwright (`forbidOnly`, and how to fail on `test.skip`/`test.fixme`).
3. **JUnit 6 basics:** Maven coordinates/BOM, minimum Java, whether Spring Boot 4.2's test starter brings JUnit 6, and the `@Tag`/naming conventions Surefire (`*Test`) vs Failsafe (`*IT`) use by default.
4. **exec-maven-plugin on Windows:** running `npm ci`, `npx ng test`, `npx ng build` and `npx playwright test` from Maven phases on Windows (`npm.cmd`/`npx.cmd` executable names, or `<executable>npm</executable>` with OS profile), passing environment variables, working directory; making a non-zero exit fail the build.
5. **Playwright `webServer`:** is `webServer` a top-level config option only, or can each `projects[]` entry define its own? Can `webServer` be an array (backend + frontend)? Options: `command`, `url`, `reuseExistingServer`, `timeout`, `env`, `cwd`, `stdout`/`stderr`, `gracefulShutdown`. Does the server process inherit `process.env` (so `OPENROUTER_API_KEY` reaches it)? How to run two configs (`--config playwright.failure.config.ts`) in sequence.
6. **A-08 decision input:** given the answers to Q5, confirm or reject the proposed design: a second config `playwright.failure.config.ts` whose `webServer` starts the backend with `APP_TIMEOUTS_JEV=1ms`, run by a second exec execution inside `verify`, with the P08 test itself restarting the backend with normal timeouts on the same temporary database. Point out any problem (ports, process cleanup on Windows, `reuseExistingServer`) and propose the simplest working alternative.
7. **Ordering inside one Maven reactor:** with modules `backend`, `frontend`, `e2e` in `app/pom.xml`, in which order do phases run (module by module), and how can the `e2e` module start the backend jar built by the `backend` module (path to the repackaged jar, `${project.parent.basedir}` usage).

## Handoff (your final answer, Markdown)
For every question: `### Qn`, bullet facts each ending with `[source: <URL or Context7 ID + query>]`. Then `### Recommendation for A-08` (one paragraph). Then `### Context7 IDs` and `### Contradictions with ADR-008`. Snippets ≤ 20 lines, copied from the source.

## Forbidden
Editing or creating files; running shell commands; reading `.env`; opening `course-materials/`; inventing APIs, flags, versions or Context7 IDs.

---

## Handoff received 2026-12-04 (OpenCode, openrouter/openai/gpt-6-luna)

Orchestrator review: 3 facts spot-checked in Context7 (Playwright project `webServer`, JUnit `LauncherSessionListener` registration, Decisions API `assets`) and the Initializr ids checked against start.spring.io; all confirmed. Items marked UNVERIFIED are settled by the implementing task that first uses them.

### Q1 — Preflight before integration tests

- JUnit supports `LauncherSessionListener` registration through `ServiceLoader` using `META-INF/services/org.junit.platform.launcher.LauncherSessionListener` on the test runtime classpath, or programmatically through `LauncherConfig`. A session listener runs before the launcher’s first test discovery and execution; Surefire/Failsafe have supported launcher sessions since 3.0.0-M6. [source: https://docs.junit.org/current/advanced-topics/launcher-api.html]
- A system property by itself does **not** register a session listener. It can gate a custom listener’s behavior. Likewise, `junit.platform.launcher.interceptors.enabled` enables discovery of `LauncherInterceptor` implementations; it is not a session-listener registration property. [source: https://docs.junit.org/current/advanced-topics/launcher-api.html]
- An exception thrown by `launcherSessionOpened` propagates: JUnit’s `DefaultLauncherSession` calls that callback directly while constructing the session, before returning the launcher to the test runner. It should fail the Failsafe run before tests execute. [source: https://github.com/junit-team/junit-framework/blob/r6.1.3/junit-platform-launcher/src/main/java/org/junit/platform/launcher/core/DefaultLauncherSession.java]
- The listener runs once **per launcher session**, not by guarantee once per Maven invocation. For a single preflight before all ITs, keep one Failsafe execution in one test JVM (`forkCount=1`) and verify that the run creates one session. [source: https://docs.junit.org/current/advanced-topics/launcher-api.html]
- **Recommendation:** Use the service file plus a custom property such as `app.preflight.enabled`; set it only in Failsafe’s `systemPropertyVariables`. Surefire may discover and invoke the listener, but it will no-op there. If literal Failsafe-only discovery is required, the service descriptor must be on a Failsafe-only classpath entry; a system property alone cannot accomplish that. `dependenciesToScan` scans dependencies for test classes—it is not a test-ordering mechanism. [source: https://docs.junit.org/current/advanced-topics/launcher-api.html; https://maven.apache.org/surefire-archives/surefire-3.5.4/maven-failsafe-plugin/examples/inclusion-exclusion.html]

### Q2 — Failing on skipped or aborted tests

- Surefire and Failsafe have `failIfNoTests`; Surefire also has `failIfNoSpecifiedTests`, and Failsafe has the corresponding option for `-Dit.test` selection. These detect no tests or no selected tests—not skipped tests. Failsafe 3.5.4 documents `failIfNoTests` as defaulting to `false`; no built-in “skipped is failure” option is documented. [source: https://maven.apache.org/surefire-archives/surefire-3.5.4/maven-surefire-plugin/test-mojo.html; https://maven.apache.org/surefire-archives/surefire-3.5.4/maven-failsafe-plugin/verify-mojo.html]
- JUnit assumptions abort tests by throwing `TestAbortedException`; the documentation does not provide a setting to convert aborted tests into failures. A `TestExecutionListener` can count `executionSkipped` events and `ABORTED` results, but throwing from its callback will not fail the run—JUnit catches and logs listener exceptions. A separate report/count check must make the build fail. [source: https://docs.junit.org/current/writing-tests/assumptions.html; https://docs.junit.org/current/api/org.junit.platform.launcher/org/junit/platform/launcher/TestExecutionListener.html]
- Vitest’s `.skip`/`test.todo` do not fail a run. `.only` is rejected in CI by default, but allowed locally by default; set `allowOnly: false` explicitly to reject it in every environment. Use a reporter or a post-run report check to fail on skips. [source: https://vitest.dev/api/test; https://vitest.dev/config/allowOnly]
- Playwright’s `forbidOnly: true` rejects focused tests, but `test.skip` and `test.fixme` are annotations that do not run their tests; no built-in skipped-test failure option is documented. A custom reporter can count skipped results and return `status: 'failed'` from `onEnd` to set a failing exit status. [source: https://playwright.dev/docs/api/class-testconfig; https://playwright.dev/docs/test-annotations; https://playwright.dev/docs/api/class-reporter]

### Q3 — JUnit 6 basics

- JUnit 6.1.3’s Maven BOM is `org.junit:junit-bom:6.1.3`; the Jupiter aggregate dependency is `org.junit.jupiter:junit-jupiter:6.1.3`. JUnit 6 requires Java 17 or newer at runtime. [source: https://docs.junit.org/current/appendix.html#dependency-metadata-junit-bom; https://docs.junit.org/current/overview.html]
- Spring Boot 4.2.0 requires at least Java 17. Its `spring-boot-starter-test` includes JUnit, and Spring Boot manages the JUnit version; the Boot docs expose a `junit-jupiter.version` override property. The Boot 4.2 docs retrieved here do not show its resolved value, so **whether that value is exactly 6.1.3 is UNVERIFIED here** (ADR-008 records it as Boot-managed 6.1.3). [source: https://docs.spring.io/spring-boot/system-requirements.html; https://docs.spring.io/spring-boot/reference/testing/test-scope-dependencies.html; https://docs.spring.io/spring-boot/appendix/dependency-versions/properties.html; https://docs/ADR/008-testing-and-evaluation.md]
- JUnit Jupiter’s `@Tag` is the JUnit Platform tagging mechanism; Surefire/Failsafe can include or exclude tags via `groups` and `excludedGroups`. Tagging does not replace their default filename patterns. Surefire defaults include `Test*`, `*Test`, `*Tests`, and `*TestCase`; Failsafe defaults include `IT*`, `*IT`, and `*ITCase`. [source: https://docs.junit.org/current/running-tests/tags.html; https://docs.junit.org/current/running-tests/build-support.html; https://maven.apache.org/surefire-archives/surefire-3.5.4/maven-failsafe-plugin/examples/inclusion-exclusion.html]

### Q4 — Exec Maven Plugin on Windows

- `exec:exec` supports an `<executable>`, arguments, `<environmentVariables>`, and `<workingDirectory>`; the working directory defaults to the Maven project’s base directory. The executable can be a path or a name found on `PATH`; the plugin documents Windows PATH lookup. [source: https://www.mojohaus.org/exec-maven-plugin/exec-mojo.html]
- The plugin docs do **not** explicitly verify direct invocation of `npm.cmd`/`npx.cmd` versus `npm`/`npx` on Windows. The ADR’s OS-family profile selecting `.cmd` executables is a reasonable proposed setup, but that exact invocation remains **UNVERIFIED by the retrieved plugin docs** and should be confirmed in the first Windows build. [source: https://www.mojohaus.org/exec-maven-plugin/exec-mojo.html]
- Use the frontend or E2E module as the working directory for its npm commands; use plugin `environmentVariables` to add/override values. The plugin’s `successCodes` parameter defines which exit codes count as successful, so do not configure non-zero codes as successes. [source: https://www.mojohaus.org/exec-maven-plugin/exec-mojo.html]
- For Playwright `webServer`, `env` defaults to inheriting `process.env`, with `PLAYWRIGHT_TEST=1` added; thus `OPENROUTER_API_KEY` is inherited when present in the Node process environment. [source: https://playwright.dev/docs/test-webserver]

### Q5 — Playwright `webServer`

- `webServer` can be configured at the top level or per project. It accepts an array for multiple servers. Project-level servers are **added to** top-level servers; they do not replace them. [source: https://playwright.dev/docs/api/class-testconfig; https://playwright.dev/docs/api/class-testproject; Context7 `/microsoft/playwright` — query: “Playwright Test 1.65 configuration webServer option: top-level versus per-project, single server vs multiple servers…”]
- Supported options include `command`, `url`, `reuseExistingServer`, `timeout`, `env`, `cwd`, `stdout`, `stderr`, and `gracefulShutdown`; `port` is deprecated in favor of `url`. `env` defaults to `process.env`. [source: https://playwright.dev/docs/test-webserver]
- On Windows, Playwright documents that `gracefulShutdown`’s `SIGTERM`/`SIGINT` behavior is ignored; absent graceful shutdown, it forcefully kills the process group. This matters if a test manually stops and replaces a server process that Playwright also owns. [source: https://playwright.dev/docs/test-webserver]
- Separate Maven executions can invoke `npx playwright test --config playwright.failure.config.ts` after the normal-config execution. Bind them to the same phase and declare the executions in the required order; Maven runs same-phase executions in declaration order. [source: https://maven.apache.org/guides/mini/guide-configuring-plugins.html; https://www.mojohaus.org/exec-maven-plugin/exec-mojo.html]

### Q6 — A-08 decision input

- The second config is supported, but a project’s `webServer` is additive to any top-level servers. Avoid starting the same backend port both globally and per project; `reuseExistingServer: false` also rejects an already-listening server rather than adopting it. [source: https://playwright.dev/docs/api/class-testproject; https://playwright.dev/docs/test-webserver]
- Having the P08 test terminate a backend owned by `webServer` and replace it on the same port creates process-ownership and port-release risks. On Windows, graceful shutdown signals are ignored; the test must wait for the old process to exit and the port to become available before restarting. Reuse of the same temporary DB also requires passing the same `APP_DB_PATH` to both starts. [source: https://playwright.dev/docs/test-webserver; docs/ADR/008-testing-and-evaluation.md §3.4]
- The simplest alternative is to keep the second Playwright config/execution but let its test fixture own **both** backend launches: start the real jar with `APP_TIMEOUTS_JEV=1ms`, exercise the failure, stop it and wait for exit/port release, then start it with normal timeouts against the same temporary DB and retry. Use `webServer` only for the frontend in this config, so Playwright is not also supervising the backend being replaced. The fixture must reliably clean up its direct child process on success and failure. [source: https://playwright.dev/docs/test-webserver; docs/plans/hsdc-implementation-plan.md §8, row A-08]

### Q7 — Ordering inside one Maven reactor

- Maven’s reactor builds projects module by module in reactor order. With `backend`, `frontend`, and `e2e` in that order and no dependency that changes the sort, `backend` completes the requested `verify` lifecycle—including its Failsafe `verify` goal—before Maven starts `frontend`, then `e2e`. A backend failure therefore prevents later modules from running under Maven’s default fail-fast behavior. [source: https://maven.apache.org/guides/mini/guide-multiple-modules.html; https://maven.apache.org/surefire-archives/surefire-3.5.4/maven-failsafe-plugin/integration-test-mojo.html; https://maven.apache.org/surefire-archives/surefire-3.5.4/maven-failsafe-plugin/verify-mojo.html]
- Spring Boot’s `repackage` goal runs on the JAR produced during `package`; without a classifier, the executable archive replaces the main artifact. In the default naming case, the E2E process can use `../backend/target/<backend-finalName>.jar` relative to `app/e2e` (typically `backend-<version>.jar` if `finalName` is not customized). [source: https://docs.spring.io/spring-boot/maven-plugin/packaging.html; https://maven.apache.org/pom.html#Build]
- `${project.parent.basedir}` was not verified in the Maven docs retrieved here and should be treated as **UNVERIFIED**. Prefer the relative module path from `${project.basedir}` or define an explicit reactor-root property in the aggregator and use that in E2E configuration. [source: https://maven.apache.org/pom.html#Properties]

### Recommendation for A-08

Proceed with the second Playwright config and sequential Maven execution, but do not let P08 replace a backend process that Playwright `webServer` is supervising: have a P08 fixture own the timeout and normal-timeout backend launches, wait for complete shutdown before reusing the port, and pass the same temporary `APP_DB_PATH` to both. Keep `reuseExistingServer: false`; configure the failure config’s `webServer` for the frontend only. This preserves the real failure/retry flow while avoiding additive project-server collisions and competing process cleanup on Windows.

### Context7 IDs

- `/junit-team/junit-framework` — JUnit Platform listener lifecycle and registration; the resolver noted that the indexed library had no JUnit 6-specific version, so current docs were served. [source: Context7 `/junit-team/junit-framework` + query “JUnit Platform LauncherSessionListener discovery and registration…”]
- `/apache/maven-surefire` and `/websites/maven_apache_surefire_maven-failsafe-plugin` — Maven Surefire/Failsafe. The Context7 query returned no useful 3.5.x parameter detail; official 3.5.4 docs were used for those facts. [source: Context7 `/apache/maven-surefire` + query “Surefire and Failsafe 3.5.x default test naming patterns…”]
- `/mojohaus/exec-maven-plugin` — Exec Maven Plugin. [source: Context7 `/mojohaus/exec-maven-plugin` + query “Exec Maven Plugin 3.x documentation for executing npm.cmd/npx.cmd…”]
- `/microsoft/playwright` — Playwright; the resolver noted no indexed 1.65-specific docs, so current docs were served. [source: Context7 `/microsoft/playwright` + query “Playwright Test 1.65 configuration webServer option…”]
- `/vitest-dev/vitest` — Vitest. Version-specific official v5.1.2 docs were used after library resolution. [source: Context7 `/vitest-dev/vitest` + query “Vitest 5.1 fail on skipped/only tests”]

### Contradictions with ADR-008

- ADR-008 §3.2 says a system property registers the listener for Failsafe. It does not: registration is via `ServiceLoader` or `LauncherConfig`; the property can only gate listener behavior. [source: https://docs.junit.org/current/advanced-topics/launcher-api.html; docs/ADR/008-testing-and-evaluation.md §3.2]
- ADR-008 §3.6 and §8 say Surefire, Failsafe, and Playwright can be configured to fail on skipped tests. The documented Maven options fail on no tests, not skips; JUnit listener exceptions are swallowed; Playwright’s `forbidOnly` addresses focus, not skips. An explicit count/report check is needed for zero skips and JUnit aborts. [source: https://maven.apache.org/surefire-archives/surefire-3.5.4/maven-failsafe-plugin/verify-mojo.html; https://docs.junit.org/current/api/org.junit.platform.launcher/org/junit/platform/launcher/TestExecutionListener.html; https://playwright.dev/docs/api/class-testconfig; docs/ADR/008-testing-and-evaluation.md §3.6, §8]
- ADR-008 §3.1 and its pipeline diagram place backend Failsafe `verify` after E2E. In a normal reactor build, the backend module completes `verify` before the frontend and E2E modules start; this is the ordering issue identified as A-07 in the plan. [source: https://maven.apache.org/guides/mini/guide-multiple-modules.html; docs/plans/hsdc-implementation-plan.md §8, row A-07]
- ADR-008 §3.4 describes P08’s own project-level `webServer`. That is supported, but its server is additive to top-level servers, not a replacement; configure the top-level backend carefully to avoid starting two processes on one port. [source: https://playwright.dev/docs/api/class-testproject; docs/ADR/008-testing-and-evaluation.md §3.4]
