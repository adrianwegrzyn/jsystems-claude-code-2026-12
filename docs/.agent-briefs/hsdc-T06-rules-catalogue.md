# Brief hsdc-T06 — Rules R1–R7 and the known-issue catalogue

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T06 · GitHub issue #11 |
| Worker | Claude Code subagent, Sonnet 5.5 |
| Runs in parallel with | other wave C rows (T07 `decision/**`, T08 `imaging/**`, T09 `llm/guard/**`, T10 `cases/validation/**`, T11 prompts/policies, T14 order/case storage, T17 frontend). Touch only your files. |
| Shell | Bash (Git Bash). Maven: `./mvnw` inside `app/`. Repository root `d:\projects\jsystems-claude-code-2026-12`; absolute paths. |

## Goal and observable outcome
`RuleEngine.evaluate(RuleInput)` returns the 7 rule results in ID order, each with exactly one allowed result, a non-empty ordered inputs map with Polish keys and a Polish one-line explanation. `KnownIssueCatalogue` answers "which entry applies to product P purchased on date D" from a hand-curated `known-issues.yaml` whose quotes are verbatim substrings of the 12 product cards; a broken catalogue fails startup.

## Specification (source of truth)
`docs/ADR/003-decision-engine.md` §3 component table (`RuleInput`, `RuleEngine`, `KnownIssueCatalogue`), §3.1 date arithmetic, §3.2 rule table, §3.3 catalogue table, §4, §5, D-003-1, §8 rows "Return window", "Warranty boundary", "Business date change", "Order states", "R6 batches", "Catalogue integrity", TAC-003-01, TAC-003-03, TAC-003-05. `docs/PRD.md` §11.2, AC-15…AC-20. ADR-000 TAC-04.

## Shared types you must use (from T04, package `pl.course.copilot.common`, frozen — read them, do not edit)
`RuleId`, `RuleOutcome`, `RuleResult`, `CaseType`, `ReasonCategory`, `OrderVerification`. If something you need is missing, stop and report; do not add it to `common`.

## Design (fixed)
- Package `pl.course.copilot.rules`. `RuleInput` record: caseType, reasonCategory, orderVerification, orderStatus (String `completed`/`cancelled`/`pending` or null), effectivePurchaseDate (LocalDate, nullable), purchaseDateSource (`ORDER`/`FORM`), effectiveProductId (Long, nullable), effectiveProductName (nullable), orderNumberEntered (nullable), businessDate. A static helper that derives the effective product from a form model name (case-insensitive, trimmed exact match against a product list passed in) may live here, but the rules must not touch the database.
- `RuleEngine` is plain Java (no Spring Web, JDBC or `llm` imports; Spring core annotations allowed). **No** `LocalDate.now()`, `Instant.now()`, `Clock.systemDefaultZone()` in `rules` (TAC-003-03): add a unit test that scans the `rules` source folder for these strings.
- Days since purchase = `ChronoUnit.DAYS.between(purchase, businessDate)`; warranty end = `purchase.plusMonths(24)`; active when businessDate ≤ end.
- Inputs map keys and explanations in Polish exactly as ADR-003 §3.2 "Inputs shown" (e.g. R4: "dni od zakupu" → "15", "limit" → "14"). R2 reasons "zamówienie anulowane" / "zamówienie w realizacji". R6 inputs: "produkt", "plik karty", "okres partii" (if any), "data zakupu", "treść wpisu" (verbatim quote).
- `src/main/resources/knowledge/known-issues.yaml`: one record per card (12 records) exactly per ADR-003 §3.3: `productId`, `cardFile`, `classification` (QUALIFIES/DOES_NOT_QUALIFY/NONE), `quote` (verbatim from the card's "Znane problemy" section), `batchFrom`/`batchTo` (optional ISO, inclusive), `relatedReasonCategories`, `note` (English). Batch periods: product 1 `2025-10-01`…`2026-12-31`; product 9 no start … `2024-10-31`. Parse with SnakeYAML (already on the classpath via the Boot starter) — no new dependency.
- `KnownIssueCatalogue` loads the YAML at startup and validates against the card files in `app.sample-data.dir`/kb (read `AppProperties` for the accessor): every quote is a verbatim substring of its card file; exactly one record per card file; `productId` equals the card's "ID w bazie" line; violation → startup failure naming the card. `lookup(productId, purchaseDate)` → entry, `NONE` or `NO_CARD`.

## Steps (failing tests first)
1. Unit tests (Surefire, no network, no Spring context needed): `ReturnWindowRuleTest`, `WarrantyRuleTest`, `BusinessDateChangeTest`, `OrderStateRulesTest`, `KnownIssueRuleTest` (R6 batches: Nexon X15 purchased 2025-09-30 → *brak znanego problemu*, 2025-10-01 and 2026-06-30 → *kwalifikuje się*; SonicWave 2024-10-31 → *kwalifikuje się*, 2024-11-01 → *brak znanego problemu*; product 60 → *brak karty produktu*; no effective product → *brak danych*; return → *nie dotyczy*), `SellerFaultRuleTest` (R7), `RuleResultContractTest` (TAC-003-01: every rule result is one of its allowed outcomes and has a non-empty inputs map, over a generated grid of inputs), `KnownIssueCatalogueIntegrityTest` (TAC-003-05: reads the 12 cards from the configured sample-data dir — default `../../course-materials/exercise-data/kb` relative to `app/backend`), `NoSystemClockTest`. Inputs and expected values exactly as ADR-003 §8.
2. Record the Red failure. Implement. Make a controlled mutation to show the integrity test catches card drift (e.g. change one character of a quote in the YAML, run, see it fail, revert).
3. `./mvnw verify` green; record counts.
4. The human skims the catalogue during review (ADR-003 §3.3 "reviewed by the team"): in the Handoff, list each record (productId, classification, batch, quote).

## Editable files
`app/backend/src/main/java/pl/course/copilot/rules/**`, `app/backend/src/main/resources/knowledge/known-issues.yaml`, `app/backend/src/test/java/pl/course/copilot/rules/**`.

## May read
The spec above, `app/backend/**`, and exactly `course-materials/exercise-data/kb/*.md` and `course-materials/exercise-data/csv/products.csv`. Nothing else in `course-materials/`.

## Forbidden
Git writes; editing `common/**`, `application.yml`, `pom.xml`; skipped tests; network; system clock in `rules`.

## Handoff
Changed files; Red output; mutation demo output; `./mvnw verify` counts + BUILD line; the catalogue listing; contradictions.

## Parallel-run rules (added by the orchestrator before dispatch)
- Other workers build the same module at the same time. **Every** Maven command must use your own build folder: `./mvnw -pl backend -Dbuild.dir=target-t06 ...` from `app/`. Never build into `target/`.
- Do not start the application; the orchestrator does startup and the evidence `verify` on the combined tree (plan decisions A-06, A-17). Your `verify` must still be green before you hand back.
- Do not delete files (blocked in this environment); list unwanted files in the Handoff.
