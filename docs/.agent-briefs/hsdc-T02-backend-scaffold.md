# Brief hsdc-T02 — Backend scaffold and build frame

| | |
|---|---|
| Plan / issue | [`docs/plans/hsdc-implementation-plan.md`](../plans/hsdc-implementation-plan.md) row T02 · GitHub issue #7 |
| Worker | Claude Code subagent, Sonnet 5.5 |
| Runs in parallel with | nothing (T02 is alone on the critical path) |
| Shell | Bash tool (Git Bash) is available; for Windows-specific commands use `powershell.exe -NoProfile -Command "..."`. Run Maven as `./mvnw` from Git Bash or `.\mvnw` from PowerShell, inside `app/`. |

## Goal and observable outcome
`app/` becomes a Maven aggregator with one module, `backend`: an empty Spring Boot **4.2.0** application on Java 25 that compiles, passes its unit tests, starts, and binds **every** configuration property from ADR-001 §3.5 with the ADR defaults into validated `@ConfigurationProperties` records. The build fails when any test is skipped.

## Specification (traceability)
ADR-001 §3.1 (initialisation), §3.5 (configuration properties) · ADR-000 §7 (environment variables), "Repository structure", D-01 · ADR-008 §3.1, §8 "Skips" row (amended 2026-12-04) · `app/AGENTS.md`.

## Facts already verified (use them; do not re-research)
- Initializr ids for Boot 4.2.0, checked against `https://start.spring.io/dependencies?bootVersion=4.2.0` on 2026-12-04: `web` → `spring-boot-starter-webmvc`, `validation`, `jdbc`, `flyway` → `spring-boot-starter-flyway`, `sqlite` → `org.xerial:sqlite-jdbc` (runtime), `actuator`, `configuration-processor` (annotationProcessor), `spring-restclient` → `spring-boot-starter-restclient`.
- Download URL (one line):
  `https://start.spring.io/starter.zip?type=maven-project&language=java&bootVersion=4.2.0&javaVersion=25&groupId=pl.course&artifactId=backend&name=backend&packageName=pl.course.copilot&packaging=jar&dependencies=web,validation,jdbc,flyway,sqlite,actuator,configuration-processor,spring-restclient`
- Extra dependencies (ADR-001 §3.1 step 3): `com.openai:openai-java:4.117.0`, `com.twelvemonkeys.imageio:imageio-jpeg:3.15.3`, `com.twelvemonkeys.imageio:imageio-webp:3.15.3`. Do **not** add `openai-java-spring-boot-starter` nor `spring-boot-jackson2`. MVC stays on Jackson 3 (`tools.jackson.*`); openai-java brings Jackson 2 on its own, which is fine.
- `spring.threads.virtual.enabled=true` enables virtual threads.
- Boot 4: use `@MockitoBean` (not `@MockBean`), `tools.jackson` packages, `RestTestClient` or JDK `HttpClient` instead of `TestRestTemplate`.
- No test runner fails on skipped tests by itself (research T01c). ADR-008 §8 therefore requires a **verify-phase report check**: fail the build when any `TEST-*.xml` under `target/surefire-reports` or `target/failsafe-reports` has a `skipped` attribute greater than 0. Suggested implementation: `maven-antrun-plugin` in phase `verify`, a `<fileset>` with `<containsregexp expression='skipped="[1-9]'/>` over both report folders, `<resourcecount>` and `<fail>` with a message naming the files. Any equivalent that needs no extra tool is fine.

## Steps (in order)
1. **Download and unpack** the Initializr zip (URL above) with `curl.exe` into a temp folder outside the repository, then copy its content into `app/backend/`. Move `mvnw`, `mvnw.cmd` and `.mvn/` from `app/backend/` to `app/`. Do not commit-stage anything; do not touch `app/AGENTS.md`, `app/CLAUDE.md`, `app/README.md`.
2. **Aggregator** `app/pom.xml`: `groupId pl.course`, `artifactId app`, `packaging pom`, `<modules><module>backend</module></modules>` (frontend and e2e are added later by the orchestrator). The backend keeps `spring-boot-starter-parent 4.2.0` as its parent and declares `<relativePath/>`.
3. **Backend pom**: add the extra dependencies; add `maven-failsafe-plugin` (goals `integration-test` and `verify`, includes the default `*IT`, `forkCount` 1, `reuseForks` true, `<systemPropertyVariables><app.preflight.enabled>true</app.preflight.enabled></systemPropertyVariables>` — the listener that reads it arrives in T05); add the skip-report check (above). Note: each pom edit triggers a security-review hook; that is expected.
4. **Red first.** Write `src/test/java/pl/course/copilot/config/AppPropertiesTest.java` (unit test, no Spring context needed; use `ApplicationContextRunner` with `@EnableConfigurationProperties` or Spring's `Binder` over a `MapConfigurationPropertySource` plus `application.yml` loaded by `YamlPropertySourceLoader`). It must assert:
   - with no overrides: `businessDate` = 2026-07-01, thresholds j1…j4 = 0.80, timeouts image/jev/agent = 20 s/15 s/25 s, chat first-token 5 s, chat total 60 s, `limits.imageMaxBytes` = 10485760, `limits.historyEntries` = 5, `image.maxEdgePx` = 1568, `image.jpegQuality` = 0.85, `jev.model` = `typesafe/jev-1.13`, analytics row limit 200 / query timeout 5 s / max corrections 2, features phase2/phase3 false, `openrouter.baseUrl` = `https://openrouter.ai/api/v1`, `openrouter.decisionsUrl` = `https://openrouter.ai/api/alpha/decisions`;
   - model ids: `IMAGE_MODEL`/`AGENT_MODEL`/`ANALYTICS_MODEL` default to `LLM_MODEL`; with `LLM_MODEL` unset they default to `openai/gpt-6-luna` (the `.env.example` value — `LLM_MODEL` is not set on this machine);
   - `app.business-date=2026-13-45` fails binding; a threshold of 0 or 1.5 fails validation (thresholds are in (0, 1]).
   Run it and confirm it fails because the classes do not exist yet (record the output).
5. **Implement** `pl.course.copilot.config.AppProperties` (one root record with nested records, or several records — your choice, keep it small), annotated `@ConfigurationProperties("app")` and `@Validated`, registered with `@ConfigurationPropertiesScan` or `@EnableConfigurationProperties` on the application class. `src/main/resources/application.yml` (delete the generated `application.properties`) contains **every** property from ADR-001 §3.5 with its default and env mapping, plus:
   - `spring.threads.virtual.enabled: true`
   - `spring.servlet.multipart.max-file-size: 10MB`, `max-request-size: 11MB`
   - `spring.config.import: optional:file:../../.env[.properties]`
   - `spring.http.clients.imperative.factory: jdk`
   - `app.db.path: ${APP_DB_PATH:./data/copilot.db}`, `app.sample-data.dir: ${APP_SAMPLE_DATA_DIR:../../course-materials/exercise-data}`
   - `app.openrouter.api-key: ${OPENROUTER_API_KEY:}` — **not** validated yet (T05 makes a missing key fail startup). Never log it.
   - Persistence comes in T03. Until then the app must start without a database: exclude the DataSource, Flyway and JdbcClient auto-configurations with `spring.autoconfigure.exclude` (find the Boot 4.2 class names in the jars or with Context7 `/spring-projects/spring-boot`), with a YAML comment `# removed in T03`.
   - `management.endpoints.web.exposure.include: health`.
6. Keep the generated `BackendApplicationTests` (`contextLoads`) only if it passes without network and without a database; otherwise delete it and say so.
7. **`.env.example`** (repository root): list every variable from ADR-000 §7 with an empty value for the key and the example values for the rest; one comment line per variable. No real values.
8. **Green**: `./mvnw -v` and `./mvnw verify` in `app/` until green. Then demonstrate the skip check with a **controlled mutation**: add `@Disabled` to one test, run `./mvnw verify`, confirm it fails with your message, then remove the mutation and run `./mvnw verify` green again.
9. **Startup** (separate check): `./mvnw -pl backend spring-boot:run` in the background, wait for `Started BackendApplication`, `curl -s localhost:8080/actuator/health` → `{"status":"UP"}`, then stop the process. Record the lines.

## Editable files
`app/pom.xml`, `app/mvnw`, `app/mvnw.cmd`, `app/.mvn/**`, `app/backend/**`, `.env.example`. Nothing else.

## May read
`docs/ADR/000-main-architecture.md`, `docs/ADR/001-backend-api.md`, `docs/ADR/008-testing-and-evaluation.md`, `app/AGENTS.md`, this brief. Do not open `course-materials/` or `.env`.

## Forbidden
Any `git` command that writes (add, commit, checkout, stash, reset, restore, clean); creating worktrees; `-DskipTests`, `-DskipITs`, `-Dmaven.test.skip`, `@Disabled` left in the tree; mocks of LLM/Jev/OpenRouter; adding the frontend or e2e modules; printing environment variable values.

## Documentation lookup
`<tool> --help` first; then Context7 (`/spring-projects/spring-boot`, `/apache/maven-surefire`, `/junit-team/junit-framework`); web last.

## Handoff (your final message)
1. Changed/created files (tree of `app/` top two levels + list of files under `app/backend/src`).
2. Commands run, each with the relevant output lines: Red run of `AppPropertiesTest` (failure reason); final `./mvnw verify` (Surefire/Failsafe counts: run, failures, errors, skipped; BUILD SUCCESS line; duration); the controlled-mutation run (failure message) and the re-run; startup lines and the health response.
3. Decisions you took within the brief (e.g. record layout, auto-config class names used in the exclusion).
4. Anything contradicting the ADRs or this brief.
