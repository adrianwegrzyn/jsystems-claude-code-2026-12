# Brief hsdc-T08 — Image detection and normalisation

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T08 |
| Worker | Claude Code subagent, Haiku 5.5 (escalation to Sonnet on ImageIO plug-in problems: stop and report) |
| Runs in parallel with | other wave C workers in the same checkout. Touch only your files. |
| Shell | Bash (Git Bash). Repository root `d:\projects\jsystems-claude-code-2026-12`; absolute paths. |

## Goal and observable outcome
Uploaded bytes are classified as JPEG, PNG or WebP by magic bytes (never by extension), decoded with ImageIO (TwelveMonkeys plug-ins), resized so the longest edge is ≤ `app.image.max-edge-px` (1568, never upscaled), flattened to RGB, and re-encoded as JPEG at quality `app.image.jpeg-quality` (0.85). Wrong signature, oversize and undecodable input produce typed errors carrying the exact Polish messages. Application startup fails when WebP decoding is unavailable.

## Specification (source of truth)
`docs/ADR/001-backend-api.md` D-001-3, §5 `POST /api/cases` validation bullets about the image, §8 rows "Signature detection" and "Resize", TAC-001-04, TAC-001-05. `docs/ADR/000-main-architecture.md` D-06. PRD AC-12, AC-13.

## Shared types (frozen, from T04 — read, do not edit)
`pl.course.copilot.common.ImageFormat` (JPEG, PNG, WEBP), `ApiException`, `ErrorCode`. `pl.course.copilot.config.AppProperties` (`image().maxEdgePx()`, `image().jpegQuality()`, `limits().imageMaxBytes()`).

## Design (fixed)
- Package `pl.course.copilot.imaging`: `ImageSignature.detect(byte[] firstBytes) → Optional<ImageFormat>` (JPEG `FF D8 FF`; PNG `89 50 4E 47 0D 0A 1A 0A`; WebP `RIFF` + 4 bytes + `WEBP`). `ImageNormalizer.normalize(byte[] upload) → NormalizedImage(byte[] jpeg, int width, int height, ImageFormat originalFormat, int originalBytes)`. Order of checks: size first (> `imageMaxBytes` → "Plik przekracza limit 10 MB"), then signature (none → "Dozwolone formaty: JPEG, PNG, WebP"), then decode (fails → "Nie udało się odczytać zdjęcia"). Throw a dedicated `ImageRejectedException` with the Polish message and the field name `image`, so T10/T15 can turn it into a field error.
- Resize with Java2D, bicubic/quality hints; alpha is flattened onto white.
- `ImagingSelfCheck`: at startup calls `ImageIO.scanForPlugins()` and decodes a WebP resource; failure → startup fails (TAC-001-05). The resource is a **copy** of the real photo `assets/example-images/laptop-2.webp` placed at `app/backend/src/main/resources/imaging/selfcheck.webp` (copy the bytes with `cp`; never generate or alter images).

## Steps (failing tests first; Surefire unit tests, no network)
1. `ImageSignatureTest` and `ImageNormalizerTest` with the 5 real files (`../../assets/example-images/` relative to `app/backend`): `laptop-1.png` (a JPEG with a `.png` name) → JPEG, `phone-1.jpg`, `phone-2.jpeg`, `phone-3.jpeg` → JPEG, `laptop-2.webp` → WEBP. Text bytes (e.g. `"hello".getBytes()`) → format error message. A byte array of 10 MB + 1 → size error (build it in the test; it is not an image). `laptop-1.png` (3024×3135) → longest edge ≤ 1568 and output ≤ 600 KB (TAC-001-04); `phone-2.jpeg` (387×516) → not upscaled; WebP → output is JPEG (`FF D8 FF`) in RGB. Truncated JPEG bytes (first 1000 bytes of `phone-1.jpg`) → "Nie udało się odczytać zdjęcia". `ImagingSelfCheckTest`: passes with the resource; a variant pointed at a missing/invalid resource throws.
2. Record the Red failure. Implement. Green.
3. `./mvnw -pl backend -Dbuild.dir=target-t08 verify` from `app/` green (feedback only; never build into `target/`).

## Editable files
`app/backend/src/main/java/pl/course/copilot/imaging/**`, `app/backend/src/main/resources/imaging/selfcheck.webp`, `app/backend/src/test/java/pl/course/copilot/imaging/**`.

## Parallel-run rules
Always `-Dbuild.dir=target-t08`; never start the application; never delete files; no git writes; never generate, edit or describe images; do not read `.env`; no skipped tests.

## Handoff
Changed files; Red output; final counts + BUILD line; measured output size/dimensions for `laptop-1.png`; contradictions.
