# ADR-003: Decision Engine — Rules, Known Issues, Thresholds and Precedence

**Date:** 2026-12-03
**Status:** Accepted
**Relates to:** [`000-main-architecture.md`](000-main-architecture.md)

---

## 1. Scope

This ADR covers the deterministic core of the application:
- rule evaluation R1–R7 (PRD 11.2) and the date arithmetic behind it;
- the curated known-issue catalogue used by R6;
- Jev thresholds and the low-confidence marking;
- the decision precedence (PRD 11.4) that turns rule results and judgments into a proposal and a next step;
- the returns and complaints policy documents.

All of it is pure code in the packages `rules` and `decision`. It has no Spring web, JDBC or LLM dependencies.

It does not cover how judgments are obtained ([002](002-llm-integration.md)) or how results are stored ([004](004-persistence.md)).

---

## 2. Technology Documentation References

| Library | Context7 ID or official docs | Used for |
|---|---|---|
| Java `java.time` (`LocalDate`, `ChronoUnit.DAYS`, `plusMonths`) | https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/time/LocalDate.html | Day counts and the 24-month boundary |
| SnakeYAML (bundled with Spring Boot) | https://docs.spring.io/spring-boot/reference/features/external-config.html | Reading `known-issues.yaml` |

Context7 IDs: see [000 Section 2](000-main-architecture.md#2-technology-documentation-references) (resolved 2026-12-04).

---

## 3. Component Design

| Component | Responsibility |
|---|---|
| `RuleInput` | An immutable snapshot of everything rules need. It carries the case type, the reason category, the order verification state, the order status (only if the order is verified) and the effective purchase date. The effective purchase date is the order date when the order is verified, and the form date otherwise. The input also holds the effective product: the order item's product id when the order is verified, otherwise the product whose name equals the form model name (case-insensitive, trimmed), otherwise none. Finally it holds the business date. |
| `RuleEngine` | Evaluates R1–R7 in order and returns `RuleResult` objects: id, Polish name, result, an ordered map of inputs with Polish keys, and a one-line Polish explanation. |
| `KnownIssueCatalogue` | Loads `resources/knowledge/known-issues.yaml` at startup and answers "which entry applies to product P purchased on date D". |
| `ThresholdPolicy` | Holds the configured thresholds for J1–J4. It marks a judgment as low-confidence when probability < threshold. Equality passes. |
| `DecisionPrecedence` | A pure function from rule results, judgments (possibly absent), the image description (possibly absent), thresholds and flags (injection detected, model stage failed) to a `Proposal`. The proposal holds the decision (nullable), the next step, a reason code, a Polish reason line, the hard-rule flag, the low-confidence judgments, the judgments used and the J3 conflict. |

### 3.1 Date arithmetic (AC-16, AC-17, AC-19)
- **Days since purchase** = the number of calendar days from the purchase date to the business date. Day 0 is the purchase date.
- **Warranty end** = purchase date plus 24 calendar months. Java's `plusMonths` clamps to the last day of the month, as the PRD assumption requires: 2024-01-31 + 24 months = 2026-01-31, and 2024-02-29 + 24 months = 2026-02-28.
- **Warranty active** when the business date ≤ the warranty end.
- No clock other than `app.business-date` is used. `LocalDate.now()` is forbidden in `rules` and `decision`, and code review checks this.

### 3.2 Rules

Results are written with these Polish labels: *spełniona*, *niespełniona*, *nie dotyczy*, *brak danych* (AC-15). R6 additionally uses its own four labels, as the PRD specifies.

| ID | Polish name | Applies | Result logic | Inputs shown |
|---|---|---|---|---|
| R1 | Zamówienie istnieje | both | VERIFIED → *spełniona*; NOT_FOUND → *niespełniona*; NOT_PROVIDED → *brak danych* | numer zamówienia |
| R2 | Status zamówienia | both | Verified order: `completed` → *spełniona*; `cancelled` → *niespełniona* (reason "zamówienie anulowane"); `pending` → *niespełniona* (reason "zamówienie w realizacji"). No verified order → *brak danych* | status zamówienia |
| R3 | Dni od zakupu | both | Always *spełniona* (informational) | data zakupu (źródło: zamówienie / formularz), data biznesowa, dni od zakupu |
| R4 | Okno zwrotu (14 dni) | return | Reason `WRONG_ITEM_DELIVERED` → *nie dotyczy*. Otherwise: days ≤ 14 → *spełniona*, else *niespełniona*. Complaint → *nie dotyczy* | dni od zakupu, limit: 14 |
| R5 | Gwarancja (24 mies.) | complaint; return with `WRONG_ITEM_DELIVERED` | business date ≤ warranty end → *spełniona*, else *niespełniona*. Other returns → *nie dotyczy* | data zakupu, koniec gwarancji, data biznesowa |
| R6 | Znany problem z karty | complaint | No effective product → *brak danych*. Product without a catalogue card → *brak karty produktu*. Card entry `NONE`, or a batch-limited entry whose period does not contain the purchase date → *brak znanego problemu*. Entry `QUALIFIES` → *kwalifikuje się*. Entry `DOES_NOT_QUALIFY` → *nie kwalifikuje się*. Return → *nie dotyczy* | produkt, plik karty, okres partii (if any), data zakupu, treść wpisu (verbatim) |
| R7 | Kategoria po stronie sklepu | both | Reason `WRONG_ITEM_DELIVERED` or `DAMAGED_IN_TRANSPORT` → *spełniona*, otherwise *nie dotyczy* | kategoria przyczyny |

Without an effective purchase date, R3, R4 and R5 return *brak danych* (inputs show "brak"). This cannot happen for a submitted case, because the purchase date is a required field (clarified at T06, 2026-12-04).

R6 classifies only which entry applies to the product. Whether the customer's symptom matches the entry is J1 (PRD 11.2).

### 3.3 Known-issue catalogue (`known-issues.yaml`)

The catalogue has one record per product card:
- `productId`, `cardFile`;
- `classification`: `QUALIFIES`, `DOES_NOT_QUALIFY` or `NONE`;
- `quote`: the verbatim text from the card's "Znane problemy" section;
- `batchFrom` and `batchTo`: optional ISO dates, inclusive;
- `relatedReasonCategories`: informational only, never used by rules;
- `note`: an English remark for maintainers.

The initial content is derived from the 12 cards in `course-materials/exercise-data/kb/`. It must be reviewed by the team before implementation is merged.

| productId | Card | Classification | Batch period | Rationale (from the card text) |
|---|---|---|---|---|
| 1 | nexon-x15.md | QUALIFIES | 2025-10-01 … 2026-12-31 | "partiach produkcyjnych 2025-Q4 i 2026 … kwalifikuja sie do wymiany" |
| 2 | nexon-x13-air.md | NONE | — | "Brak znanych wad seryjnych"; the hinge sensitivity is a handling note, not a defect |
| 3 | aurix-probook-14.md | DOES_NOT_QUALIFY | — | OLED flicker after a driver update; "nie kwalifikuje sie jako wada sprzetowa" |
| 4 | velar-slim-17.md | NONE | — | "Brak znanych wad seryjnych" |
| 5 | pixelon-p9-pro.md | DOES_NOT_QUALIFY | — | Cracked back glass is mechanical damage; "nie podlega gwarancji" |
| 6 | pixelon-p9-lite.md | NONE | — | "Brak znanych wad seryjnych" |
| 7 | nexon-tab-s8.md | NONE | — | No serial defect; the stylus note is relevant to return completeness and goes in the returns policy |
| 8 | aurix-view-27q.md | DOES_NOT_QUALIFY | — | Up to 3 dead subpixels are within the ISO norm |
| 9 | sonicwave-anc-700.md | QUALIFIES | … 2024-10-31 (no start) | "Pierwsze partie (do 2024-10) … wada uznawana" |
| 10 | velar-watch-2.md | DOES_NOT_QUALIFY | — | Damage after diving with breathing apparatus is excluded |
| 11 | primelink-ax6-router.md | NONE | — | "Brak znanych wad seryjnych" |
| 12 | nexon-x15-creator.md | NONE | — | The card explicitly excludes the X15 battery issue |

The other 48 products have no card, so R6 returns *brak karty produktu* for them (AC-20). The production batch period is approximated by the purchase date (PRD Section 12).

### 3.4 Thresholds (AC-23, AC-24)
- `app.jev.thresholds.j1` … `j4`: each in (0, 1], default 0.80. They are configurable through `application.yml` or environment variables, with no code change.
- Each case stores the four applied values in `applied_thresholds_json` at the moment the JEV stage completes.
- A judgment is low-confidence when its probability is below its own threshold. Only judgments **used by the decision path** (Section 3.5) can force *Wymaga weryfikacji*. Unused judgments are still displayed with their marks.
- Final values are selected on the evaluation set and documented in `docs/eval/threshold-selection.md` (see 008).

### 3.5 Decision precedence (PRD 11.4, first match wins)

Notation:
- Jx = the value of judgment x. "Jx confident" means that Jx is present and not low-confidence.
- `img` = the image description.
- "Seller-fault" means R7 is *spełniona*.

| Step | Condition | Proposal decision | Next step | Judgments used |
|---|---|---|---|---|
| 1 | R2 *niespełniona* because the order is cancelled | Odrzucona | Propozycja gotowa | — |
| 2a | R1 *spełniona* and (R4 *niespełniona* or R5 *niespełniona*) | Odrzucona | Propozycja gotowa | — |
| 2b | R1 not *spełniona* and (R4 *niespełniona* or R5 *niespełniona*) | Odrzucona | Wymaga weryfikacji | — |
| 3 | Forced verification. Any of:<br>• R1 not *spełniona*<br>• R2 pending<br>• R7 *spełniona*<br>• R6 *nie kwalifikuje się* with J1 = tak<br>• a model stage failed<br>• injection detected<br>• the decision from steps 4b–7 is Częściowy zwrot | R7 → Uznana; R6 not-qualifying match → Odrzucona; otherwise the decision computed by steps 4b–7, or **none** when the judgments are missing | Wymaga weryfikacji | as in the step that computed the decision |
| 4 | Any judgment used by the path of steps 4b–7 is low-confidence | Decision from steps 4b–7 | Wymaga weryfikacji | path-dependent |
| 4b | J4 = Dopytaj klienta (confident), or `img.imageQuality` ≠ OK | J3 | Dopytaj klienta | J4 (and J3) |
| 5a | Complaint, R6 *kwalifikuje się*, J1 = tak, J2 = nie | Uznana | Propozycja gotowa | J1, J2 |
| 5b | Complaint, J2 = tak | Odrzucona (user damage) | Propozycja gotowa | J2 |
| 5c | Complaint, R6 ∈ {*brak karty produktu*, *brak znanego problemu*, *brak danych*}, or (R6 ∈ {*kwalifikuje się*, *nie kwalifikuje się*} and J1 = nie); and J2 = nie | J3 | Wymaga weryfikacji (service diagnosis) | J2, J3 |
| 6a | Return, R4 *spełniona*, J2 = nie, `img.signsOfUse` = NONE, `img.appearsComplete` ≠ NO, `img.inOriginalBox` ≠ NO, `img.damageVisible` = false | Uznana | Propozycja gotowa | J2 |
| 6b | Return, R4 *spełniona*, and (`img.signsOfUse` = MINOR or `img.appearsComplete` = NO or `img.inOriginalBox` = NO) and `img.damageVisible` = false | Częściowy zwrot → step 3 applies | Wymaga weryfikacji | J2 |
| 6c | Return, R4 *spełniona*, and ((J2 = tak and `img.signsOfUse` = CLEAR) or `img.damageVisible` = true) | Odrzucona | Propozycja gotowa | J2 |
| 7 | Otherwise (for example a return where J2 and the image disagree) | J3 | J4 | J3, J4 |
| 7c | Any case decided in steps 3–6 (not a hard rule) where J3 differs from the decision | Unchanged, marked as a conflict (`j3Conflict`) | Wymaga weryfikacji | J3 |
| 8 | AGENT stage: `ownReadingAgrees` = false | Unchanged (a hard rule from steps 1–2 is never changed) | Wymaga weryfikacji, Konflikt section | — |

Evaluation order and how to read the table:
- The function evaluates steps 1 → 2 first. If neither matches, it computes the *candidate* decision from steps 4b → 7 (first match wins). It then applies step 4 and step 3 to the candidate's next step, choosing the stricter of the two. Step 8 is applied after the AGENT stage.
- "Stricter" orders the next steps as: Wymaga weryfikacji > Dopytaj klienta > Propozycja gotowa.
- **Hard-rule cases (steps 1–2) and the next step:** the hard rule fixes the **decision**, and nothing can change it. However, two step-3 triggers still raise the **next step** to Wymaga weryfikacji, because the PRD requires it explicitly:
  - injection detected (AC-31);
  - a model stage failed (flow 4.8, AC-43).

  The same applies to the agent's disagreement in step 8 and to a seller-fault reason (R7 *spełniona*), because the returns policy sends every wrong-item case to verification. In every other hard-rule case the next step stays Propozycja gotowa (flow 4.3).
- **Clarifications** (an ADR interpretation, added to PRD 11.4 on 2026-12-04):
  - Step 4b places flow 4.5 (*Dopytaj klienta*), which PRD 11.4 does not position explicitly. An unclear or non-device image also triggers it.
  - Step 6 uses the image description fields to separate "minor signs or an incomplete set" from "clear signs of use or damage". J2 is binary and cannot make that distinction alone.
  - Step 5b follows PRD 11.4 literally (*Propozycja gotowa*). Step 4 still forces verification when J2 is not confident.
- **Review decisions** (independent review of T07, accepted by the team on 2026-12-04):
  - **A1** Seller fault without Jev: R7 decides *Uznana* with Wymaga weryfikacji even when the JEV stage failed; "decision none" applies only when no rule decided.
  - **A2** Conflict: in any non-hard-rule case, J3 different from the decision marks a conflict and raises the next step (row 7c). Step 7 itself cannot conflict, because its decision is J3.
  - **A3** A known issue on the card whose symptom does not match (J1 = nie) and no user damage goes to service diagnosis (5c), the same as a product without a card.
  - **A4** A return with visible damage is rejected (6c); a return without the original box is a partial refund (6b); `UNKNOWN` never blocks 6a.
  - **A5** A wrong item delivered past the warranty stays *Odrzucona* (step 2a) with Wymaga weryfikacji (see the hard-rule paragraph above).
  - **A6** Step 4b triggered only by the image still uses J4 and J3, so a low J4 or J3 turns it into Wymaga weryfikacji.
  - **A7** Step 3 over a 4b candidate gives Wymaga weryfikacji (the stricter next step).
  - **A8** "Missing Jev" in Section 8: hard-rule *decisions* are unchanged; the model failure still raises the next step.
  - **A9** J1 counts only when R6 is *kwalifikuje się* or *nie kwalifikuje się*; precedence derives this from R6 itself.
  - Injection reported by the AGENT stage (`injectionSuspected`) raises the next step the same way as the deterministic detector (applied with step 8).
- A proposal decision of **none** happens only when the JEV stage failed and no hard rule decided the case. The panel then shows "Brak propozycji — decyzję podejmuje konsultant". The case's `differsFromProposal` is null and Phase 3 counts it separately ([007](007-override-statistics.md)).
- The customer history never enters precedence (PRD 8: history is context only).

### 3.6 Policy documents (PRD Section 8 "External document references")

Both files are written in Polish. They are injected into the agent and chat prompts and must not cite historical decisions.

**`policies/returns-policy.md`** must include:
- the 14-day window counted from the order date;
- the conditions: no signs of use, complete, in the original box;
- the seller-fault exception for a wrong item delivered: no 14-day or signs-of-use condition, the warranty limit still applies, and the case always goes to verification;
- that a partial refund applies to minor signs of use or an incomplete set, with the amount set by a human;
- the Nexon Tab S8 note that a missing stylus is not an incomplete set;
- that B2B rules are not applied.

**`policies/complaints-policy.md`** must include:
- the 24-month warranty;
- the exclusion of mechanical damage caused by the user;
- qualifying versus non-qualifying known issues, referring to the catalogue by product;
- the rule that a complaint without a known issue and without user damage goes to service diagnosis;
- the transport-damage seller-fault rule;
- that the choice between repair and replacement is not made by the system;
- that customer history is context only.

---

## 4. Data Structures

- **RuleResult:** `id` (R1–R7), `name` (Polish), `result`, `inputs` (an ordered map of Polish labels to display strings, e.g. "dni od zakupu" → "15", "limit" → "14"), `explanation` (Polish).
  - `result` is one of `SPELNIONA`, `NIESPELNIONA`, `NIE_DOTYCZY`, `BRAK_DANYCH`, or for R6 one of `KWALIFIKUJE_SIE`, `NIE_KWALIFIKUJE_SIE`, `BRAK_ZNANEGO_PROBLEMU`, `BRAK_KARTY_PRODUKTU`, plus `BRAK_DANYCH` and `NIE_DOTYCZY`.
- **KnownIssueEntry:** as in 3.3.
- **AppliedThresholds:** j1, j2, j3, j4 (decimals), capturedAt.
- **Proposal:**
  - `decision`: a Decision or null;
  - `nextStep`;
  - `reasonCode`: e.g. `STEP1_CANCELLED`, `STEP2A_RETURN_WINDOW`, `STEP3_SELLER_FAULT`, `STEP4_LOW_CONFIDENCE`, `STEP5A_KNOWN_ISSUE`, …;
  - `reasonLinePl`: the one-line reason shown next to the badge (PRD 9.2);
  - `decidedByHardRule`;
  - `judgmentsUsed`, `lowConfidence`;
  - `j3Conflict` (boolean), `agentConflict` (boolean, set in AGENT).

---

## 5. Interface Contracts

| Interface | Input | Output | Errors |
|---|---|---|---|
| `RuleEngine.evaluate(RuleInput)` | Snapshot (Section 3) | List of 7 RuleResults in ID order | None. Missing data produces *brak danych*, not exceptions |
| `KnownIssueCatalogue.lookup(productId, purchaseDate)` | Product id, date | Applicable entry or NONE / NO_CARD | Startup failure on an invalid YAML or a quote not found in its card |
| `DecisionPrecedence.decide(rules, judgments?, image?, thresholds, flags)` | As named | Proposal | None (total function) |
| `DecisionPrecedence.applyAgentReading(proposal, agrees)` | Proposal, boolean | Proposal (step 8) | None |

---

## 6. Technical Decisions

### D-003-1 Known issues are a curated catalogue with verbatim quotes
**Status:** Accepted
**Date:** 2026-12-03
**Context:**
- R6 is a deterministic rule, but the cards are free Polish text.
- Batch periods are written informally: "2025-Q4 i 2026", "do 2024-10".
- One card excludes another product's issue (X15 Creator).
**Decision:** Maintain `known-issues.yaml` by hand. A unit test enforces three things: every quote occurs verbatim in its card file; every card file has exactly one record; every `productId` matches the card's "ID w bazie" line. R6 cites the quote verbatim (AC-27).
**Rejected alternatives:**
- Classifying cards with an LLM at startup: non-deterministic, and it would make R6 depend on a model.
- A regex over the card text: brittle for 12 differently phrased entries.
**Consequences:**
- (+) R6 is exact and explainable, and card drift is caught by tests.
- (-) Every new card needs a manual catalogue entry.
**Review trigger:** If cards are added regularly or more than 50 cards exist.

### D-003-2 Precedence as one total pure function with reason codes
**Status:** Accepted
**Date:** 2026-12-03
**Context:**
- PRD 11.4 has eight ordered steps with interactions: step 3 overrides the next step, and step 4 depends on the path.
- AC-46 requires 100% agreement on hard-rule cases.
**Decision:**
- Implement precedence as a single pure function that returns a reason code for every outcome.
- Specify it with a table-driven unit test: one row per step and per clarification above, covering every rule-result combination that can reach a different step.
**Rejected alternatives:**
- A rules engine library (Drools or similar): heavy, and it hides the order.
- Letting the agent LLM decide: violates PRD 8, which says a model never makes the decision and hard rules always win.
**Consequences:**
- (+) Fully testable without a network; reason codes feed the panel and the evaluation report.
- (-) Changing the policy requires a code change and a test change.
**Review trigger:** If the team wants business users to edit precedence without deployments.

---

## 7. Diagrams

### Component diagram
```mermaid
classDiagram
  class RuleInput
  class RuleEngine {
    +evaluate(RuleInput) List~RuleResult~
  }
  class KnownIssueCatalogue {
    +lookup(productId, purchaseDate) KnownIssueEntry
  }
  class ThresholdPolicy {
    +mark(Judgment) Judgment
  }
  class DecisionPrecedence {
    +decide(rules, judgments, image, thresholds, flags) Proposal
    +applyAgentReading(proposal, agrees) Proposal
  }
  RuleEngine --> RuleInput
  RuleEngine --> KnownIssueCatalogue
  DecisionPrecedence --> ThresholdPolicy
```

### Precedence flow
```mermaid
flowchart TD
  S[Rule results + judgments + image description] --> A{R2 cancelled?}
  A -- yes --> A1[Odrzucona, Propozycja gotowa]
  A -- no --> B{R4 or R5 niespełniona?}
  B -- yes, R1 spełniona --> B1[Odrzucona, Propozycja gotowa]
  B -- yes, no verified order --> B2[Odrzucona, Wymaga weryfikacji]
  B -- no --> C[Compute candidate from steps 4b-7]
  C --> C1{Jev missing?}
  C1 -- yes --> C2[Decision none]
  C1 -- no --> D{4b: J4 ask customer or image unclear?}
  D -- yes --> D1[J3, Dopytaj klienta]
  D -- no --> E{Complaint?}
  E -- yes --> E1[5a / 5b / 5c]
  E -- no --> F[6a / 6b / 6c]
  E1 --> G{matched?}
  F --> G
  G -- no --> H[7: J3 + J4, conflict check 7c]
  G -- yes --> I
  H --> I[Apply step 4 low confidence]
  D1 --> I
  C2 --> J
  I --> J[Apply step 3 forced verification]
  J --> K[Proposal: decision, next step, reason code]
  K --> L[AGENT stage: step 8 agent disagreement]
```

### R6 evaluation sequence
```mermaid
sequenceDiagram
  participant R as RuleEngine
  participant K as KnownIssueCatalogue
  R->>R: Case type complaint? else NIE_DOTYCZY
  R->>R: Effective product known? else BRAK_DANYCH
  R->>K: lookup(productId, purchaseDate)
  alt no card
    K-->>R: NO_CARD → BRAK_KARTY_PRODUKTU
  else entry NONE or date outside batch
    K-->>R: NONE → BRAK_ZNANEGO_PROBLEMU (input: poza okresem partii when applicable)
  else QUALIFIES / DOES_NOT_QUALIFY
    K-->>R: entry with verbatim quote
  end
```

---

## 8. Testing Strategy

Everything here is unit-tested without a network. These tests are the specification and are written before the code (TDD).

### Test scenarios for this area

| Scenario | Type | Input | Expected output | Edge cases |
|---|---|---|---|---|
| Return window | Unit | Business date 2026-07-01; purchase 2026-06-17 (day 14) and 2026-06-16 (day 15) | R4 *spełniona* / *niespełniona*, inputs "dni od zakupu: 14/15, limit: 14" | `WRONG_ITEM_DELIVERED` → *nie dotyczy* |
| Warranty boundary | Unit | Purchase 2024-07-01, business dates 2026-07-01 and 2026-07-02 | *spełniona* / *niespełniona* | Purchase 2024-01-31 → end 2026-01-31; 2024-02-29 → 2026-02-28 |
| Business date change | Unit | The same input with business dates 2026-07-01 and 2026-08-01 | Only R3–R5 differ | — |
| Order states | Unit | VERIFIED completed / cancelled / pending; NOT_FOUND; NOT_PROVIDED | R1/R2 as in the table; the form date is used only when the order is not verified | — |
| R6 batches | Unit | Nexon X15 purchased 2025-09-30 / 2025-10-01 / 2026-06-30; SonicWave 2024-10-31 / 2024-11-01 | none / qualifies / qualifies; qualifies / none | Product 60 (no card) → *brak karty produktu*; unknown model name → *brak danych* |
| Catalogue integrity | Unit | `known-issues.yaml` + the 12 card files | Each quote is a verbatim substring of its card; 12 records; ids match "ID w bazie" | Card edited → test fails |
| Precedence table | Unit (table-driven) | One row per step 1, 2a, 2b, 3 (each trigger), 4, 4b, 5a, 5b, 5c, 6a, 6b, 6c, 7, 7c, 8 | Expected decision, next step, reason code | Threshold equal to the probability → not low-confidence |
| Hard rule versus Jev | Unit | Day-15 return with J3 = accepted at 0.99 | Odrzucona, Propozycja gotowa, `decidedByHardRule` | Step 8 disagreement, an injection or a failed model stage keeps Odrzucona and changes the next step to Wymaga weryfikacji |
| Missing Jev | Unit | Rules only, `modelStageFailed` | Hard-rule decisions unchanged (next step Wymaga weryfikacji); R7 → Uznana; otherwise decision none, Wymaga weryfikacji | — |
| History ignored | Unit | Identical inputs with 0 and 10 earlier complaints | Identical proposal | — |

### Technical acceptance criteria

- TAC-003-01: Every rule returns exactly one of its allowed results, together with a non-empty inputs map (AC-15).
- TAC-003-02: The precedence unit tests contain at least one row for every reason code. A reason code without a row fails a meta-test that compares the enum values with the tested codes.
- TAC-003-03: No class in `rules` or `decision` calls `LocalDate.now()`, `Instant.now()` or `Clock.systemDefaultZone()`.
- TAC-003-04: For any input in which steps 1–2 match, no combination of judgments, agent reading or injection flag changes the proposal decision.
- TAC-003-05: The catalogue integrity test runs on every verification and reads the card files from `APP_SAMPLE_DATA_DIR`.
