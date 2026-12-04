# Brief hsdc-T17 — Frontend scaffold, brand theme, shell and core services

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T17 |
| Worker | Claude Code subagent, Sonnet 5.5 |
| Runs in parallel with | backend wave C workers (they only touch `app/backend/**`). You own `app/frontend/**`. |
| Shell | Bash (Git Bash) and `powershell.exe -NoProfile -Command` when Windows-specific. Repository root `d:\projects\jsystems-claude-code-2026-12`; absolute paths. Node 24.22.1, npm 11.19.1 are installed. |

## Goal and observable outcome
An Angular 22.3 app in `app/frontend` with the brand theme, the shell (logo, product name, "Data biznesowa: {RRRR-MM-DD}", phase-aware navigation), lazy routes with placeholder pages, `ConfigService` loaded before the app renders (full-page Polish error on failure), and an `SseClient` that streams typed SSE events from POST requests. A Maven module `app/frontend/pom.xml` runs `npm ci`, `npx ng test --watch=false` and `npx ng build` and fails on any test failure, skipped/focused test, or build warning.

## Specification (source of truth)
`docs/ADR/005-frontend.md` §3.1 (initialisation), §3.2 (routes, shell), §3.3 (state, ConfigService), §3.5 (SseClient — every bullet), §3.7 (theming — every bullet), D-005-2, §8 (tests for this area), TAC-005-01/02. `docs/ADR/001-backend-api.md` §4 `ConfigResponse` and "SSE event types" (the TypeScript types mirror them), §5 `GET /api/config`. `docs/ADR/008-testing-and-evaluation.md` §3.1 row 4, §8 "Skips" row (amended). `docs/design-guidelines.md`, `assets/design-tokens.json`, `assets/homepage.png` (brand reference). PRD AC-48, AC-49.

## Facts already verified (research T01b — `docs/.agent-briefs/hsdc-T01b-frontend-research.md` has sources)
- `npx -y @angular/cli@22.3 new frontend --directory app/frontend --style=scss --ssr=false --routing --skip-git --package-manager=npm --test-runner=vitest --zoneless --defaults --interactive=false` (run from the repository root). Pass `--zoneless` explicitly.
- `npx ng add @angular/material --defaults --interactive=false` (theme is replaced later). Palette: `npx ng generate @angular/material:theme-color --primary-color="#800000" --tertiary-color="#1565C0" --directory=src` → `_theme-colors.scss`; apply with `mat.theme((color: (primary: …, tertiary: …, theme-type: light), typography: (plain-family, brand-family: Poppins stack), density: 0))`.
- HttpClient streaming: `reportDownloadProgress: true`, `observe: 'events'`, `responseType: 'text'`; `partialText` is **cumulative** — slice the new suffix. Never set `reportUploadProgress`. Unsubscribe aborts the fetch.
- `eventsource-parser@4.1.3`: `import { createParser } from 'eventsource-parser'`; `createParser({ onEvent, onError })`, `parser.feed(chunk)`; event has `event`, `data`, `id`.
- ngx-markdown 22.1.1 + marked 18 (install now, used in T20). Vitest: `ng test --watch=false`, `--include` for one spec; `allowOnly: false`; **no built-in fail-on-skip** → add a check (custom Vitest reporter through the builder's `runnerConfig`, or a JSON report + a small Node check script run by Maven). `ng build` has no warnings-as-errors flag → budgets with error levels, plus the Maven step must fail if the build output contains `WARNING` (e.g. a small Node wrapper script `scripts/build-strict.mjs` that runs `ng build` and exits 1 on warnings).
- Proxy `proxy.conf.json`: `{ "/api": { "target": "http://localhost:8080" } }` referenced by the `serve` target. SSE through the Vite proxy is unverified — that spike is T18's first step, not yours.
- exec-maven-plugin on Windows: npm/npx are `.cmd` files; ADR-008 §3.1: a profile activated by OS family `windows` only sets the executable names `npm.cmd`/`npx.cmd`. Verify it works on this machine.

## Design (fixed)
- `app/frontend/src/app/`: `core/` (`ConfigService` + `provideAppInitializer`, `SseClient`, `sse-event.ts` types for `case`, `stage`, `done`, `delta`, `tool`, `message`, `error`, `api-error.ts` problem+json mapping), `shared/` (empty for now except what the shell needs), `features/new-case/`, `features/case/`, `features/analytics/`, `features/stats/` with placeholder standalone pages ("Nowa sprawa", "Sprawa #{id}", "Analityka", "Statystyki zmian decyzji") lazily loaded per ADR-005 §3.2; `/analityka` and `/statystyki` guarded by `features.phase2/phase3`.
- Shell header per ADR-005 §3.2 (logo left, product name, business date, nav items of enabled phases only). All visible text Polish (AC-48). Copy `assets/logo.svg` and `assets/favicon.png` into `app/frontend/public/` (copy, do not modify).
- Theme per ADR-005 §3.7; no hard-coded hex outside the theme file.
- `app/frontend/pom.xml`: `groupId pl.course`, `artifactId frontend`, packaging `pom`, exec executions bound to phases: `npm ci` (generate-resources), tests (test), strict build (package). Windows profile for `.cmd`. Do **not** add the module to `app/pom.xml` — give the orchestrator the exact `<module>` line in your Handoff.

## Steps (failing tests first)
1. Scaffold (commands above), install `ngx-markdown@22.1.1 marked@18 eventsource-parser@4.1.3` with exact versions, proxy, theme, public assets.
2. Red first: `shell.spec.ts` (header shows "Data biznesowa: 2026-07-01" from a stubbed `ConfigService` value; with phase2=false the *Analityka* link is absent; with phase3=true *Statystyki zmian decyzji* is present), `sse-client.spec.ts` (using `HttpTestingController` or a fake `HttpBackend` emitting `DownloadProgress` events — this is our own HTTP boundary, not an LLM: chunks split mid-event are parsed correctly; cumulative `partialText` is not double-counted; stream ending without `done` → error "Połączenie z serwerem zostało przerwane"; 400 problem+json → mapped field errors), `config.service.spec.ts` (failure → full-page error text "Nie udało się połączyć z serwerem"). Run `npx ng test --watch=false` and record the failure.
3. Implement until green. Add the skip/only and build-warning checks; demonstrate each with a controlled mutation (add `it.skip` → the check fails; revert).
4. Run `cd app/frontend && ../mvnw -f pom.xml verify` (the wrapper is in `app/`; or `cd app && ./mvnw -f frontend/pom.xml verify`) and record counts. Do not run the backend.
5. Startup: `npx ng serve` in the background is **not** yours — the orchestrator does it (port 4200 is shared). Instead run `npx ng build` and report the output size.

## Editable files
`app/frontend/**` only (including `package.json`, `package-lock.json`, `pom.xml`, `proxy.conf.json`, `public/`).

## Forbidden
Git writes; editing anything outside `app/frontend/`; `app/pom.xml`; mocking any LLM/Jev (frontend tests use our own HTTP test doubles only at the Angular `HttpClient` boundary); skipped/focused tests; deleting files; reading `.env`; generating images.

## Handoff
Changed/created files (top-level tree of `app/frontend`); commands with outputs (scaffold, installs with versions, Red run, final Vitest counts incl. skipped, the mutation demos, `mvn verify` of the module, build size); the `<module>` line for `app/pom.xml`; any deviation from ADR-005 (with reason); contradictions.
