# Brief hsdc-T01b — Research: frontend libraries

| | |
|---|---|
| Plan | [`docs/plans/hsdc-implementation-plan.md`](../plans/hsdc-implementation-plan.md), row T01b |
| Worker | OpenCode headless, `openrouter/openai/gpt-6-luna`, read-only (`opencode.jsonc`) |
| Runs in parallel with | T01a (backend research), T01c (test tooling research). No shared files. |

## Goal
Produce verified, sourced facts that the frontend briefs (T17–T20, T29, T32) will rely on. You do not write code or edit files. Your only output is the report described under "Handoff".

## Context (read only these)
- `docs/ADR/000-main-architecture.md` §2 (versions)
- `docs/ADR/005-frontend.md` (all of it: §3.1 initialisation, §3.5 streaming client, §3.7 theming, D-005-2, D-005-3, §8 testing)
- `docs/design-guidelines.md` and `assets/design-tokens.json` (brand colours and fonts)
Do not open anything under `course-materials/`.

## Documentation lookup order
1. Context7 MCP: `resolve-library-id`, then `query-docs`, one concept per query, matched to the versions in ADR-000 §2 (Angular 22.3, Angular Material 22.3.2, ngx-markdown 22.1.1, eventsource-parser 4.1.3, Vitest 5.1).
2. Web fetch of official pages (angular.dev, material.angular.dev, GitHub READMEs, npm) only when Context7 has no answer.
Never answer from memory. A fact without a source is marked `UNVERIFIED`.

## Questions (answer every one)
1. **`ng new` for Angular 22.3:** the exact non-interactive command (`npx @angular/cli@22.3 new <name> ...`) with flags for: standalone (default?), routing, style=scss, SSR off, skip git, skip install or not, package manager npm, test runner (Vitest is the default? flag name), zoneless default. Which files it generates for tests and build.
2. **Angular Material 22.3:** `ng add @angular/material` non-interactive flags (theme choice, typography, animations); the M3 theme generation schematic (`ng generate @angular/material:theme-color`) — its options to generate a palette from a primary colour hex and where it writes the SCSS; how to apply the generated palette with `mat.theme(...)` and override typography (font family) in `styles.scss`.
3. **HttpClient streaming for SSE (D-005-2):** with `provideHttpClient(withFetch())`, does `observe: 'events', reportProgress: true, responseType: 'text'` deliver `HttpDownloadProgressEvent.partialText` incrementally for a POST with a `multipart/form-data` body? Is `partialText` cumulative? How is the request cancelled (unsubscribe → `AbortController`)? Any Angular 22 change here.
4. **eventsource-parser 4.1.3:** the API (`createParser({ onEvent, onError, onRetry })`, `parser.feed(chunk)`, `parser.reset()`), the event object fields (`event`, `data`, `id`), ESM import path.
5. **ngx-markdown 22.1.1 with marked 18:** installation, `provideMarkdown()` options, sanitisation default (is `SecurityContext.HTML` sanitising by default; how to keep it on), rendering a string via `<markdown [data]="...">`, required peer dependencies (marked version range; is `marked` 18 compatible).
6. **Vitest unit tests in Angular 22:** the builder (`@angular/build:unit-test`), how to run once without watch (`ng test --watch=false`), how to run a single spec (`--include`), how test failures and skipped tests are reported, and how to make the run fail on skipped/`only` tests if possible.
7. **Production build warnings:** how to make `ng build` fail on warnings (budgets `error` levels in `angular.json`; any CLI flag), and which warnings appear by default for a new app.
8. **Dev-server proxy:** `proxy.conf.json` format for `/api` → `http://localhost:8080`, and whether the Angular dev server (Vite) buffers or streams `text/event-stream` responses through the proxy (any known issue, and the documented fix).

## Handoff (your final answer, Markdown)
For every question: `### Qn`, then bullet facts, each ending with `[source: <URL or Context7 ID + query>]`. Then `### Context7 IDs` (library, version covered, ID). Then `### Contradictions with ADR-005` listing anything in ADR-005 that the docs contradict. Code snippets ≤ 20 lines, copied from the source.

## Forbidden
Editing or creating files; running shell commands; reading `.env`; opening `course-materials/`; inventing APIs, flags, versions or Context7 IDs.
