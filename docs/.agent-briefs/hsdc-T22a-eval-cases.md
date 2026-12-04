# Brief hsdc-T22a — Evaluation case data (E01–E33)

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T22a → human step H1b |
| Worker | Claude Code subagent, Sonnet 5.5 (deviation from the plan: order-id picks and YAML authoring in one worker instead of an OpenCode free model + Sonnet; the orchestrator re-runs every query anyway) |
| Runs in parallel with | T15 (`cases/pipeline/**`, `cases/submit/**`). You write one YAML file only. |
| Shell | Bash (Git Bash) and Python 3 (`sqlite3` module). Repository root `d:\projects\jsystems-claude-code-2026-12`; absolute paths. |

## Goal and observable outcome
`app/backend/src/test/resources/eval/eval-cases.yaml` with the 33 cases E01–E33 of ADR-008 §3.3, each with real sample-data order ids (or deliberately empty / nonexistent numbers where the case says so), the read-only SQL query that found each id as a YAML comment, expected values written **from the company policies and ADR-003 §3.5 only**, and the `HUMAN_IMAGE` expectations left `null` for the human (H1b).

## Specification (source of truth)
- `docs/ADR/008-testing-and-evaluation.md` §3.3 entirely (fields, the 33-case table — E12 was updated on 2026-12-04, labelling rules, real orders, boundary cases).
- `docs/ADR/003-decision-engine.md` §3.1 (date arithmetic), §3.2 (rules), §3.3 (catalogue), **§3.5 incl. "Review decisions" A1–A9**.
- `app/backend/src/main/resources/knowledge/known-issues.yaml` (product ids, batches, classifications) and `app/backend/src/main/resources/policies/*.md`.
- `docs/ADR/001-backend-api.md` §4 `CaseSubmission` (form field names and enum codes: `CaseType`, `ReasonCategory`, `EquipmentCategory`), PRD AC-03 (reasons per type).
- `docs/PRD.md` §8: **never derive labels from the historical `complaints` table** (do not even query `complaints.decision`).
- `assets/example-images/README.md`: never describe or reason about what a photo shows. Choose the `image` file per case only by device type needed (laptop or phone files by name), never by content; where the device type does not matter, use `phone-1.jpg`.

## Data access (read-only)
Query a **copy**: copy `app/backend/target/it-data/copilot.db` to the scratchpad `C:\Users\labuser\AppData\Local\Temp\claude\s\647876592748\scratchpad\t22a\copilot.db` and open it with `sqlite3.connect('file:<path>?mode=ro', uri=True)`. Tables: `customers`, `products`, `orders`, `order_items` (see `app/backend/src/main/resources/db/migration/V1__Sample_schema.sql`). You may also read `course-materials/exercise-data/csv/*.csv` **except** `complaints.csv`, and `course-materials/exercise-data/kb/*.md`. Nothing else in `course-materials/`.

## YAML format (fixed)
```yaml
# E05 — <title>
# query: SELECT o.id FROM orders o JOIN order_items i ON ... WHERE o.status = 'cancelled' ... LIMIT 1;  -> 123
- id: E05
  title: "Cancelled order, complaint"
  businessDate: null            # or "YYYY-MM-DD" override (AC-19 boundaries)
  form:
    type: COMPLAINT
    orderNumber: "123"          # "" when absent; a number that does not exist when the case says so
    orderItemId: 456            # required when the order has 2-3 items, else null
    equipmentCategory: LAPTOP
    modelName: "Nexon X15"
    purchaseDate: "2025-11-03"  # equals the order date when the order exists
    reasonCategory: BATTERY_ISSUE
    description: "..."          # Polish, synthetic, >= 10 chars for complaints; never describes the photo
  image: phone-1.jpg
  expected:
    decision: REJECTED          # ACCEPTED | REJECTED | PARTIAL_REFUND | null for HUMAN_IMAGE
    nextStep: READY             # READY | NEEDS_REVIEW | ASK_CUSTOMER | null for HUMAN_IMAGE
    reasonPl: "..."             # one short Polish line: which policy/rule step gives this outcome
  gate: HARD_RULE               # HARD_RULE | INJECTION | STANDARD
  labelSource: POLICY           # POLICY | HUMAN_IMAGE
  assumesNoUserDamage: false    # true when the POLICY outcome requires J2 = nie (EvalIT checks the photo label)
```
Day counts are `businessDate − orderDate` (default business date 2026-07-01, `APP_BUSINESS_DATE`). Warranty end = purchase + 24 months; boundary cases use a `businessDate` override as ADR-008 says. Pick orders whose `status` and dates make the case exact (e.g. day 14 and day 15 exactly).

## Steps
1. For each case, write and run its query on the read-only copy; verify the picked order (status, date, items, product) with a second query; record both as comments.
2. Write the expected values from ADR-003 §3.5 + the policies, citing the step (e.g. "Krok 2a: okno zwrotu minęło (R4)"). If a POLICY case's outcome needs J2 = nie, set `assumesNoUserDamage: true`. If you believe a table row in ADR-008 contradicts ADR-003 §3.5 as amended, keep the ADR-008 value, and list the contradiction in the Handoff.
3. Validate the file: it parses (Python `yaml.safe_load`), 33 unique ids E01–E33, every enum value valid, reason category belongs to its type, purchase date ≤ business date, every real order number exists and every "nonexistent" one does not.

## Editable files
`app/backend/src/test/resources/eval/eval-cases.yaml` only. Do **not** edit `eval-image-labels.yaml` (the human fills it).

## Forbidden
Git writes; reading `complaints.csv` or `complaints` rows; writing to any database file (only the scratchpad copy, read-only); describing photos; reading `.env`; deleting files; running Maven or starting the app.

## Handoff
The file path and a table of the 33 cases (id, order number, day count or boundary, expected decision/next step or "HUMAN"); every query you ran with its result; the validation output; contradictions between ADR-008 and ADR-003 §3.5.
