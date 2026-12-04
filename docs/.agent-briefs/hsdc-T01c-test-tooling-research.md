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
