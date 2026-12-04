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

---

## Handoff received 2026-12-04 (OpenCode, openrouter/openai/gpt-6-luna)

Orchestrator review: 3 facts spot-checked in Context7 (Playwright project `webServer`, JUnit `LauncherSessionListener` registration, Decisions API `assets`) and the Initializr ids checked against start.spring.io; all confirmed. Items marked UNVERIFIED are settled by the implementing task that first uses them.

### Q1

- **Command:** use explicit flags to avoid relying on defaults. Omitting `--skip-install` keeps dependency installation enabled; the CLI documents `skip-install` as false by default. `standalone` defaults to true and Vitest is the default runner.  
  ```bash
  npx -y @angular/cli@22.3 new frontend --directory app/frontend --style=scss --ssr=false --routing --skip-git --package-manager=npm --test-runner=vitest --zoneless --defaults --interactive=false
  ```
  [source: https://angular.dev/cli/new; Context7 `/angular/angular-cli` + “ng new options for Angular 22.3”]
- `--zoneless` is available, but the CLI docs/schema do not specify its default for generation. Angular’s runtime change detection is zoneless by default from v21; to ensure the generated app omits `zone.js`, include `--zoneless`. **The generated-app default for omitting `zone.js` is UNVERIFIED.** [source: https://angular.dev/cli/new; Context7 `/angular/angular` + “Angular 22 zoneless change detection default for newly generated ng new application”]
- The starter app includes `src/app/app.spec.ts`, `tsconfig.spec.json` and an `angular.json` test target using `@angular/build:unit-test` (Vitest by default). Its build target uses `@angular/build:application` and includes the app entry point, index and global stylesheet; with the command above, the stylesheet is SCSS. [source: https://angular.dev/guide/testing; Context7 `/angular/angular-cli` + “Generated angular.json targets: application builder, vitest runner”; https://github.com/angular/angular-cli/blob/main/packages/schematics/angular/application/index.ts]
- `--routing`, `--style=scss`, `--ssr=false`, `--skip-git`, `--package-manager=npm`, `--test-runner=vitest` and `--interactive=false` are supported options. [source: https://angular.dev/cli/new]

### Q2

- The Material `ng add` schematic schema exposes `project` and `theme`; its prebuilt-theme choices include `azure-blue`, `rose-red`, `magenta-violet` and `cyan-orange`. The schema’s default theme is `azure-blue`. A non-interactive invocation can set the theme and disable prompts with `--defaults --interactive=false`; no `--typography` or `--animations` option appears in the schema. [source: https://raw.githubusercontent.com/angular/components/main/src/material/schematics/ng-add/schema.json; https://angular.dev/cli/add]
- The Material getting-started guide also describes an interactive typography question, but does not document a corresponding CLI flag or its non-interactive answer. It documents the theme and typography prompts, not an animations prompt. Those prompt defaults/animation behavior are **UNVERIFIED**. [source: Context7 `/angular/material2-docs-content` + “Install Angular Material with ng add”; https://material.angular.dev/guide/getting-started]
- `theme-color` requires `primaryColor`; optional palette inputs include `tertiaryColor`, plus secondary, neutral, neutral-variant and error colors. `directory` selects the workspace-relative output directory; Sass output is the default (`isScss: true`) and generates `_theme-colors.scss` there, or at the project root if no directory is given. [source: https://github.com/angular/components/blob/main/src/material/schematics/ng-generate/theme-color/README.md; Context7 `/angular/components` + “Material 3 Custom Theme schematic > Options”]
- A primary/tertiary palette can be generated with `ng generate @angular/material:theme-color --primary-color="#800000" --tertiary-color="#1565C0" --directory=src`. The exported `$primary-palette` and `$tertiary-palette` can be passed to `mat.theme()`. Set `theme-type: light` explicitly; `plain-family` and `brand-family` accept the Poppins family stack from the design guidelines.  
  ```scss
  @use '@angular/material' as mat;
  @use './theme-colors' as brand;

  html {
    color-scheme: light;
    @include mat.theme((
      color: (primary: brand.$primary-palette,
              tertiary: brand.$tertiary-palette, theme-type: light),
      typography: (plain-family: 'Poppins, "Poppins Fallback", Arial, sans-serif',
                   brand-family: 'Poppins, "Poppins Fallback", Arial, sans-serif'),
      density: 0,
    ));
  }
  ```
  [source: https://github.com/angular/components/blob/main/src/material/schematics/ng-generate/theme-color/README.md; Context7 `/angular/material2-docs-content` + “Theme with typography map”; `docs/design-guidelines.md` Typography]

### Q3

- Angular’s fetch backend reads the response body with a stream reader and emits a `DownloadProgress` event for each reader chunk when download progress is enabled. For `responseType: 'text'`, `partialText` is cumulative—not just the latest chunk. This applies to the response stream independently of whether the request body is multipart; Angular serializes `FormData` as `multipart/form-data`. Actual delivery of distinct chunks still depends on the server, network and proxy forwarding them incrementally. [source: https://raw.githubusercontent.com/angular/angular/main/packages/common/http/src/fetch.ts; https://angular.dev/guide/http/making-requests]
- The current documented option is `reportDownloadProgress: true`. Angular’s fetch source also treats `reportProgress` as enabling download reporting, but `reportDownloadProgress` is the specific documented option. Do not set `reportUploadProgress`: the fetch backend does not support it and throws an error. [source: https://angular.dev/guide/http/making-requests; https://raw.githubusercontent.com/angular/angular/main/packages/common/http/src/fetch.ts]
- Unsubscribing aborts the in-flight fetch through its `AbortController`. This aborts the client request; it does not guarantee that server-side processing already started is stopped. [source: https://angular.dev/guide/http/making-requests; Context7 `/angular/angular` + “Fetch backend aborts the in-flight request via AbortController on unsubscription”]
- Angular’s current docs identify fetch as the default backend. No Angular 22-specific change to the incremental `partialText` behavior was found; use the documented `reportDownloadProgress` option. [source: https://angular.dev/guide/http/making-requests; https://raw.githubusercontent.com/angular/angular/main/packages/common/http/src/fetch.ts]

### Q4

- The v4.1.3 ESM API is imported from the package root: `import { createParser } from 'eventsource-parser'`. Create it with `createParser({ onEvent, onError, onRetry })`, feed string chunks using `parser.feed(chunk)`, and call `parser.reset()` before reuse. [source: https://github.com/rexxars/eventsource-parser/blob/v4.1.3/README.md; Context7 `/rexxars/eventsource-parser` + “createParser”]
- `onEvent` receives an `EventSourceMessage` with `data` and the `event` and `id` fields; `onRetry` receives the retry interval in milliseconds, and `onError` receives a parse error. [source: https://github.com/rexxars/eventsource-parser/blob/v4.1.3/README.md; Context7 `/rexxars/eventsource-parser` + “createParser API callbacks onEvent onError onRetry”]

### Q5

- Install with `npm install ngx-markdown marked@^18.0.0`. The v22.1.1 package declares `marked` peer compatibility as `^17.0.0 || ^18.0.0`, so marked 18 is compatible. Required peers include Angular core/common/platform-browser `^22.0.0`, RxJS `^6.5.3 || ^7.4.0`, and marked; optional peers cover plugins such as Prism, Mermaid and KaTeX. [source: https://github.com/jfcere/ngx-markdown/blob/v22.1.1/README.md; https://registry.npmjs.org/ngx-markdown/22.1.1]
- For standalone use, register `provideMarkdown()` in application providers and import `MarkdownComponent` where used. With default settings, sanitization is enabled through Angular `DomSanitizer` using `SecurityContext.HTML`; keep that default by not overriding `sanitize` or setting `disableSanitizer`. [source: https://github.com/jfcere/ngx-markdown/blob/v22.1.1/README.md; Context7 `/jfcere/ngx-markdown` + “Configure sanitization with provideMarkdown and SANITIZE token”]
- Render a variable with `<markdown [data]="markdown"></markdown>`. `provideMarkdown()` also accepts configuration such as `markedOptions`; a remote `[src]` loader is not needed for rendering an in-memory string. [source: https://github.com/jfcere/ngx-markdown/blob/v22.1.1/README.md]

### Q6

- The Angular unit-test target uses the `@angular/build:unit-test` builder. Use `ng test --watch=false` for a one-time run; Angular’s testing guide documents the equivalent `ng test --no-watch --no-progress`. Use `ng test --include=src/app/example.spec.ts` to select a spec file relative to the project source root. [source: https://angular.dev/cli/test; https://angular.dev/guide/testing; Context7 `/angular/angular` + “Switch the test target to the @angular/build:unit-test builder”]
- The default Vitest reporter reports passing, failing and skipped counts; failed tests make the run fail. Skipped tests are reported but no built-in “fail on any skipped test” option was found in the documented Angular/Vitest configuration. A report check or custom reporter would be needed to enforce zero skips. [source: https://angular.dev/guide/testing; Context7 `/vitest-dev/vitest` + “Final output after tests have finished”; `/vitest-dev/vitest` + “JSON reporter: numPassedTests, testResults assertionResults status”]
- Vitest fails on focused `.only` tests by default in CI; set `allowOnly: false` in Vitest configuration to enforce this independent of CI. Angular’s builder can load a custom Vitest configuration via `runnerConfig`. [source: https://vitest.dev/guide/filtering.html; https://angular.dev/guide/testing; Context7 `/vitest-dev/vitest` + “Focusing Tests and Suites with .only”]

### Q7

- There is no documented general `ng build` CLI flag to turn all warnings into errors. For size budgets, use `maximumError` (and `minimumError`, where applicable) rather than warning thresholds; an error-level budget fails the build. [source: https://angular.dev/tools/cli/build; https://angular.dev/cli/build; Context7 `/angular/angular-cli` + “Budgets > Budget Definition”]
- The CLI docs list the generated-app budget defaults as an initial bundle warning at 500 kB and error at 1 MB, and a component stylesheet warning at 4 kB and error at 8 kB. A fresh app produces no budget warning unless a threshold is crossed. CommonJS dependencies can produce build warnings when present; the generated starter’s actual output was not run here. [source: https://angular.dev/tools/cli/build]

### Q8

- An object-form `proxy.conf.json` for the `/api` prefix can be:
  ```json
  {
    "/api": {
      "target": "http://localhost:8080"
    }
  }
  ```
  Reference it with the `serve` target’s `proxyConfig` option. Angular’s dev-server accepts object-form proxy entries and passes them to its Vite-based server. [source: https://github.com/angular/angular-cli/wiki/stories-proxy; Context7 `/angular/angular-cli` + “Loading the dev-server proxyConfig file”; `/vitejs/vite` + “server.proxy”]
- Vite’s proxy documentation describes routing and proxy options but does not state whether `text/event-stream` is buffered or guarantee incremental SSE forwarding, nor does it document a specific SSE buffering fix. **Proxy streaming behavior remains UNVERIFIED**; an end-to-end stream through the actual dev proxy is still required. [source: Context7 `/vitejs/vite` + “Vite dev server proxy for /api to localhost:8080: proxy configuration, streaming Server-Sent Events text/event-stream buffering issues and documented fixes”; `docs/ADR/005-frontend.md` D-005-2]

### Context7 IDs

- Angular CLI, 22.3 requested; current docs served, no indexed 22.3 release: `/angular/angular-cli`
- Angular, 22.3 requested; current docs served, no indexed 22.3 release: `/angular/angular`
- Angular Material, 22.3.2 requested; closest indexed 22.3.x release served: `/angular/material2-docs-content`
- Angular Components / Material schematics, version not pinned in query: `/angular/components`
- eventsource-parser 4.1.3: `/rexxars/eventsource-parser`
- ngx-markdown 22.1.1: `/jfcere/ngx-markdown`
- Vitest 5.1 requested; current docs served, no indexed 5.1 release: `/vitest-dev/vitest`
- Vite, version not pinned in query: `/vitejs/vite`

### Contradictions with ADR-005

- **§3.1 / Angular CLI zoneless default:** Angular runtime change detection is documented as zoneless by default from v21, but the `ng new` docs do not verify that the generator omits `zone.js` by default. To guarantee a no-`zone.js` scaffold, specify `--zoneless`; ADR-005’s “defaults confirmed” claim is not fully verified by the consulted docs. [source: https://angular.dev/cli/new; Context7 `/angular/angular` + “Angular 22 zoneless change detection default for newly generated ng new application”]
- **§3.1 / Material setup wording:** the Material schema exposes `project` and `theme` options, while the getting-started guide also describes an interactive typography question. This is a distinction between schematic flags and setup prompts; the typography prompt’s non-interactive default is not documented in the sources consulted. [source: https://raw.githubusercontent.com/angular/components/main/src/material/schematics/ng-add/schema.json; Context7 `/angular/material2-docs-content` + “Install Angular Material with ng add”]
- **D-005-3 / raw HTML:** default `SecurityContext.HTML` sanitization is confirmed, but the documentation does not establish that every raw HTML element in Markdown is suppressed. “Sanitized” should not be treated as evidence that all raw HTML is never rendered. [source: https://github.com/jfcere/ngx-markdown/blob/v22.1.1/README.md; Context7 `/jfcere/ngx-markdown` + “Configure sanitization with provideMarkdown and SANITIZE token”]
- **D-005-2:** the incremental, cumulative `partialText` behavior and unsubscribe cancellation are supported by the Angular fetch implementation. Proxy buffering remains explicitly unresolved; the consulted Vite and Angular proxy docs do not settle that point. [source: https://raw.githubusercontent.com/angular/angular/main/packages/common/http/src/fetch.ts; Context7 `/vitejs/vite` + “Vite dev server proxy … streaming Server-Sent Events …”]
