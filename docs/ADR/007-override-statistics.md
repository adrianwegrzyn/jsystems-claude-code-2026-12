# ADR-007: Override Statistics (Phase 3)

**Date:** 2026-12-03
**Status:** Accepted
**Relates to:** [`000-main-architecture.md`](000-main-architecture.md)

---

## 1. Scope

Phase 3 shows the override statistics page (PRD 4.11, 9.4, AC-59). This ADR covers the metric definitions, the aggregation queries, the API contract and the tests.

The UI is in [005](005-frontend.md). The source columns are in [004](004-persistence.md).

---

## 2. Technology Documentation References

| Library | Context7 ID or official docs | Used for |
|---|---|---|
| Spring `JdbcClient` | https://docs.spring.io/spring-framework/reference/data-access/jdbc/core.html | Aggregation queries |
| Angular Material date range picker | https://material.angular.dev/components/datepicker/overview | Date filter |

Context7 IDs: see [000 Section 2](000-main-architecture.md#2-technology-documentation-references) (resolved 2026-12-04).

---

## 3. Component Design

| Component | Responsibility |
|---|---|
| `StatsController` | `GET /api/stats/overrides`; returns 404 when `app.features.phase3=false` |
| `OverrideStatsService` | Validates the range, runs four aggregate queries on the app read data source and computes the shares |
| `StatsRepository` | SQL over `cases` joined with `products` for product names |

### Metric definitions
- **Finalized case:** `status = CLOSED`, which means a final decision exists.
- **Case with an AI proposal:** a finalized case with `proposed_decision IS NOT NULL`. Cases without a proposal (JEV failed and no hard rule, see 003) are counted separately as "bez propozycji AI" and excluded from the share.
- **Overridden case:** a case with an AI proposal and `differs_from_proposal = 1`, meaning the human's final decision differs from the AI proposal (AC-40, AC-59). A human decision that equals the proposal (for example on *Wymaga weryfikacji*) is **not** an override.
- **Share:** overridden ÷ cases with an AI proposal, as a percentage with one decimal. Shown as "—" when the denominator is 0.
- **Date filter:** applies to the date part of `decided_at`, the real decision timestamp in UTC, with inclusive bounds. Both bounds are optional: without them, all finalized cases count. The business date is not used here, because it is fixed in the PoC while decisions are made in real time.
- **Breakdowns:**
  - by `case_type`;
  - by `reason_category`;
  - by product: `product_id` joined with `products.name`, where a missing product is labelled "Produkt nieznany".

  Each breakdown row shows: finalized, with proposal, overridden, share. Rows are sorted by share descending, then by finalized count descending.

---

## 4. Data Structures

**OverrideStatsResponse**
- `from` and `to`: dates or null
- `summary`: {finalized, withProposal, withoutProposal, overridden, sharePercent (nullable)}
- `byType`: [{code, label, finalized, withProposal, overridden, sharePercent}]
- `byReasonCategory`: the same shape
- `byProduct`: [{productId (nullable), productName, finalized, withProposal, overridden, sharePercent}]

---

## 5. Interface Contracts

### `GET /api/stats/overrides?from=YYYY-MM-DD&to=YYYY-MM-DD`
- **Input:** optional `from` and `to`. An invalid date → `400` "Nieprawidłowa data". `from` > `to` → `400` "Data początkowa nie może być późniejsza niż końcowa".
- **Output:** `200 OverrideStatsResponse`.
- **Empty range:** a response with zeros and empty breakdowns. The UI shows "Brak zakończonych spraw w wybranym okresie".
- **Phase 3 disabled:** `404`.

---

## 6. Technical Decisions

### D-007-1 The override is computed from the stored flag, not by recomputing proposals
**Status:** Accepted
**Date:** 2026-12-03
**Context:**
- Thresholds and the policy can change over time.
- The statistics must reflect what the agent saw when they decided.
**Decision:** Use `differs_from_proposal` and `proposed_decision`, both stored when the decision is saved (001, 004).
**Rejected alternatives:**
- Recomputing the proposal with the current thresholds: it would rewrite history.
**Consequences:**
- (+) Stable and auditable numbers.
- (-) Cases decided before Phase 3 shipped count only if those columns were filled. They are, because they belong to Phase 1.
**Review trigger:** If later iterations re-run rules or Jev after the chat (PRD "Later iterations").

### D-007-2 Cases without an AI proposal are excluded from the share
**Status:** Accepted
**Date:** 2026-12-03
**Context:** When Jev fails and no hard rule applies, there is nothing to override.
**Decision:** Count such cases in `withoutProposal` and exclude them from the share's denominator.
**Rejected alternatives:**
- Counting them as overrides: inflates the share.
- Counting them as agreements: deflates the share.
**Consequences:**
- (+) An honest metric.
- (-) One more number to explain in the UI. It appears in the summary line.
**Review trigger:** If model failures exceed 5% of cases, which would make this group significant.

---

## 7. Diagrams

### Request sequence
```mermaid
sequenceDiagram
  actor M as Manager
  participant UI as OverrideStatsPage
  participant C as StatsController
  participant S as OverrideStatsService
  participant DB as SQLite (app read DS)
  M->>UI: Choose a date range
  UI->>C: GET /api/stats/overrides?from&to
  C->>S: validate range
  S->>DB: summary aggregate over CLOSED cases
  S->>DB: group by case_type / reason_category / product
  DB-->>S: counts
  S->>S: shares, sort, Polish labels
  S-->>UI: 200 OverrideStatsResponse
```

### Metric derivation
```mermaid
flowchart LR
  A[CLOSED cases in range] --> B{proposed_decision present?}
  B -- no --> C[withoutProposal]
  B -- yes --> D[withProposal]
  D --> E{differs_from_proposal = 1?}
  E -- yes --> F[overridden]
  E -- no --> G[agreed]
  F --> H[share = overridden / withProposal]
  D --> H
```

---

## 8. Testing Strategy

### Test scenarios for this area

| Scenario | Type | Input | Expected output | Edge cases |
|---|---|---|---|---|
| Metric math | Integration (SQLite, no model) | Cases inserted through the repository: 4 confirmed (AI), 3 manual equal to the proposal, 2 manual different, 1 without a proposal, 1 open | finalized 10, withProposal 9, overridden 2, share 22.2%, withoutProposal 1; the open case is excluded | All cases without a proposal → share null |
| Breakdowns | Integration | The same data spread across types, reasons and products | Correct counts per group; sorted by share then count | Missing product → "Produkt nieznany" |
| Date filter | Integration | `decided_at` on the bounds | Inclusive bounds | `from` > `to` → 400 with the message |
| End to end | E2E (real stack, 008) | Cases created and decided through the real UI with real models, then the statistics page opened | The numbers match the decisions made in the test | Empty range → empty-state text |

The statistics module calls no model. Its integration tests create the input rows through the same repository code that the application uses. These rows are application state, not substitutes for any external endpoint.

### Technical acceptance criteria

- TAC-007-01: The share equals overridden ÷ withProposal, rounded half-up to one decimal, and is null when withProposal = 0.
- TAC-007-02: A human decision equal to the AI proposal is never counted as an override.
- TAC-007-03: The range filter uses the `cases(decided_at)` index: `EXPLAIN QUERY PLAN` for the summary query shows an index search, checked in an integration test.
