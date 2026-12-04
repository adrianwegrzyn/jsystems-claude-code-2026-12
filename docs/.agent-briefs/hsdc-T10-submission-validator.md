# Brief hsdc-T10 — Case submission validator

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T10 |
| Worker | Claude Code subagent, Haiku 5.5 |
| Runs in parallel with | other wave C workers in the same checkout. Touch only your files. |
| Shell | Bash (Git Bash). Repository root `d:\projects\jsystems-claude-code-2026-12`; absolute paths. |

## Goal and observable outcome
A pure validator collects **all** field errors of a case submission and returns each with the exact Polish message from the PRD/ADR, so the controller (T15) can answer `400` with `fieldErrors`.

## Specification (source of truth)
`docs/ADR/001-backend-api.md` §4 `CaseSubmission`, §5 `POST /api/cases` "Validation" list (every message verbatim), D-001-2, §8 rows "Field validation messages", "Reason category vs type", TAC-001-03. PRD AC-03, AC-04, AC-09…AC-12.

## Shared types (frozen, from T04 — read, do not edit)
`pl.course.copilot.common`: `CaseType`, `ReasonCategory` (with `type()` and `forType`), `EquipmentCategory`. `pl.course.copilot.config.AppProperties` (`businessDate()`, `limits()`).

## Design (fixed) — package `pl.course.copilot.cases.validation`
- `CaseSubmissionForm` record (the JSON part `case`): `CaseType type`, `String orderNumber`, `Long orderItemId`, `EquipmentCategory equipmentCategory`, `String modelName`, `LocalDate purchaseDate`, `ReasonCategory reasonCategory`, `String description`, `boolean continueWithoutOrder`.
- `SubmissionValidator.validate(CaseSubmissionForm form, ImagePart image /* nullable: present, count */, OrderContext order /* nullable: found?, itemCount */) → Map<String, String>` (field → message, insertion-ordered; empty = valid). The image format/size/decoding checks belong to T08's `ImageNormalizer`; this validator only checks presence and count of the image.
- Messages (exact): type missing → "Wybierz typ zgłoszenia"; reason missing → "Wybierz kategorię przyczyny"; reason not of the type → "Kategoria przyczyny nie pasuje do typu zgłoszenia"; purchase date after business date → "Data zakupu nie może być późniejsza niż {RRRR-MM-DD}" (the business date; equal date is valid); complaint description shorter than `descriptionMinComplaint` (after trim) → "Opis jest wymagany dla reklamacji (min. 10 znaków)"; description longer than `descriptionMax` → "Opis może mieć maksymalnie 2000 znaków"; no image → "Dodaj zdjęcie urządzenia"; more than one image → "Dodaj dokładnie jedno zdjęcie"; order found with 2–3 items and no `orderItemId` → "Wybierz pozycję zamówienia"; equipment category missing → "Wybierz kategorię sprzętu"; model name blank → "Podaj model urządzenia"; purchase date missing → "Podaj datę zakupu". If ADR-001 §5 or the PRD gives a different wording for any of these, **the ADR/PRD wording wins** — check every message against them and report each one you changed or that has no source (the orchestrator will confirm the unsourced ones).

## Steps (failing tests first; Surefire unit tests, no network)
1. `SubmissionValidatorTest`: one test per message (TAC-001-03), all errors collected at once, purchase date equal to business date valid, RETURN + BATTERY_ISSUE → reason/type error, 2000 chars ok / 2001 not, complaint "123456789" (9) invalid / 10 valid, return with empty description valid.
2. Record the Red failure. Implement. Green.
3. `./mvnw -pl backend -Dbuild.dir=target-t10 verify` from `app/` green (feedback only).

## Editable files
`app/backend/src/main/java/pl/course/copilot/cases/validation/**`, `app/backend/src/test/java/pl/course/copilot/cases/validation/**`.

## Parallel-run rules
Always `-Dbuild.dir=target-t10`; never start the app; never delete files; no git writes; do not read `.env`; no skipped tests.

## Handoff
Changed files; Red output; final counts + BUILD line; the message table with the source (ADR line / PRD AC) of each message or "no source"; contradictions.

## Note from T04 (orchestrator)
`ApiExceptionHandler` maps `ApiException` (with `fieldErrors`) to 400 problem+json, but Spring's `MethodArgumentNotValidException` is **not** mapped and falls through to the generic 500. The validator must therefore report errors by throwing `ApiException(VALIDATION_FAILED, fieldErrors)`, not through Bean Validation on the controller argument. T15 must keep it that way or add a handler (with a test).
