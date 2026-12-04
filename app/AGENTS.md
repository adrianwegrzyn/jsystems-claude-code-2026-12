# App rules (Hardware Service Decision Copilot)

Scoped rules for work inside `app/`. The root `AGENTS.md` still applies; this file adds the stack and the testing rule. The source of truth is `docs/ADR/` (start at `000-main-architecture.md`).

## Stack
- `backend/`: Java 25, Spring Boot 4.2 (Spring MVC, virtual threads, SSE), SQLite + Flyway + `JdbcClient`, openai-java (OpenRouter Chat Completions), Jev through the OpenRouter Decisions API.
- `frontend/`: Angular 22 + Angular Material, npm.
- `e2e/`: Playwright Test on the real stack.
- Maven Wrapper lives in `app/`.

## The one verification command
```
cd app
.\mvnw verify
```
It runs, in order: backend unit tests, the preflight, real-endpoint integration tests, the evaluation set, frontend tests and build, and Playwright E2E. Use nothing else as evidence that a change works.

## Never
- Mock, stub or record LLM or Jev responses (no WireMock, MockWebServer, fixture JSON of model output, fake clients).
- Skip tests: `@Disabled`, assumptions on a missing key, `-DskipTests`, `-DskipITs`, `-Dmaven.test.skip`, `.only`.
- Add a "fast" profile or script that runs a subset of the suite as verification.
- Lower the evaluation gates (100% for hard rules and injection, 90% for the rest) to make a run pass.

A missing `OPENROUTER_API_KEY` must fail the build. Use the real photos in `assets/example-images/` for uploads; never generate images, and never put a photo's content into prompts or test inputs.

## Run for manual QA
- Backend: `.\mvnw -pl backend spring-boot:run` (from `app/`).
- Frontend: `npx ng serve` (in `app/frontend`), proxy `/api` → `:8080`.
