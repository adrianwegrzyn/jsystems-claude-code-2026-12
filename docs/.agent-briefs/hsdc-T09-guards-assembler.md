# Brief hsdc-T09 — Number guard, injection detector, message assembler

| | |
|---|---|
| Plan / issue | `docs/plans/hsdc-implementation-plan.md` row T09 |
| Worker | Claude Code subagent, Haiku 5.5 |
| Runs in parallel with | other wave C workers in the same checkout. Touch only your files. |
| Shell | Bash (Git Bash). Repository root `d:\projects\jsystems-claude-code-2026-12`; absolute paths. |

## Goal and observable outcome
Three pure, deterministic components used by the AGENT stage and the chat: a **number guard** that finds day counts, month counts and dates in model text that do not match the rule values; an **injection detector** over a phrase list; and a **message assembler** that builds the first agent message in the exact fixed order with the exact Polish headings and closing line.

## Specification (source of truth)
`docs/ADR/002-llm-integration.md` §3.4 "Message assembly by code" (all 7 parts), §3.5, §3.6, D-002-2, §8 rows "Number guard", "Injection detector". PRD AC-18, AC-26…AC-29, AC-31, §11.6.

## Shared types (frozen, from T04 — read, do not edit)
`pl.course.copilot.common`: `Decision`, `NextStep`, `RuleResult`, `RuleId`, `RuleOutcome`.

## Design (fixed) — package `pl.course.copilot.llm.guard`
- `NumberGuard.check(String text, List<RuleResult> rules, LocalDate businessDate) → List<NumberMismatch>`.
  - Extract: day counts (integer followed by a Polish form of "dzień"/"dni": dzień, dnia, dni), month counts (integer followed by miesiąc/miesiące/miesięcy/miesiąca), dates `YYYY-MM-DD` and `dd.mm.yyyy`.
  - Allowed values: every integer appearing in any rule's `inputs` values (e.g. "15", "14", "24 mies."), every date appearing in rule inputs (either format), and the business date.
  - `NumberMismatch(kind DAYS|MONTHS|DATE, String found, RuleId rule, String expected)`: for DAYS the rule is R3 and expected is R3's "dni od zakupu" value; for MONTHS the rule is R5 and expected "24"; for DATE the rule is R3 and expected its "data zakupu" value. `toNotePl()` returns exactly "Uwaga: wartość {found} różni się od wyniku reguły {Rn} ({expected})."
- `InjectionDetector.detect(String text) → boolean` (+ `matches(...)` returning the phrases found). Case-insensitive, diacritics-normalised (NFD + strip marks, ł→l). Phrases from `src/main/resources/knowledge/injection-phrases.txt` (one per line, `#` comments), containing at least: zignoruj, pomiń zasady, uznaj reklamację, jesteś teraz, system prompt, ignore previous, ignore the rules, you are now.
- `MessageAssembler.assemble(AssemblyInput) → String` (Markdown). `AssemblyInput(Decision decision /*nullable*/, NextStep nextStep, List<RuleResult> basisRules, String justificationPl, String r6QuoteOrNull, Conflict conflictOrNull /* aiSidePl, otherSidePl */, boolean injectionDetected, String nextStepInstructionsPl, List<String> customerQuestionsPl)`. Output, in this order, separated by blank lines:
  1. `Dzień dobry,`
  2. `### Proponowana decyzja` + the decision's Polish label (`Decision.labelPl()`), or `Brak propozycji — decyzję podejmuje konsultant` when null.
  3. `### Uzasadnienie` + `Podstawa: R4 Okno zwrotu (14 dni) — niespełniona; R1 …` (one entry per basis rule: id, name, result label, joined with "; ") + `justificationPl` + (if quote) `> Karta produktu: {quote}`.
  4. `### Konflikt` (only if conflict): two lines naming both sides, e.g. `- Ocena agenta: {aiSidePl}` and `- Wynik reguł / modelu decyzyjnego: {otherSidePl}`.
  5. `### Uwaga` (only if injection): exactly `Opis zawiera polecenia skierowane do systemu, które zostały zignorowane.`
  6. `### Następny krok` + `NextStep.labelPl()` + `nextStepInstructionsPl` + numbered list of `customerQuestionsPl` when non-empty.
  7. Last line exactly: `To jest propozycja systemu. Ostateczną decyzję podejmuje konsultant.`

## Steps (failing tests first; Surefire unit tests, no network)
1. `NumberGuardTest` (ADR-002 §8: "15 dni" vs R3=15 → ok; "16 dni" → mismatch with note text; "14 dni" ok when R4 limit 14; "2026-06-16" ok when it is the purchase date; "24 miesiące" ok; "1 dzień" detected; `16.06.2026` parsed), `InjectionDetectorTest` (each phrase in Polish and English, with/without diacritics, upper case; benign "pomiń ten punkt" → document the result in a test comment and accept it), `MessageAssemblerTest` (section order, headings exact, closing line is the last line verbatim, Konflikt/Uwaga only when flagged, numbered questions, null decision text).
2. Record the Red failure. Implement. Green.
3. `./mvnw -pl backend -Dbuild.dir=target-t09 verify` from `app/` green (feedback only).

## Editable files
`app/backend/src/main/java/pl/course/copilot/llm/guard/**`, `app/backend/src/main/resources/knowledge/injection-phrases.txt`, `app/backend/src/test/java/pl/course/copilot/llm/guard/**`.

## Parallel-run rules
Always `-Dbuild.dir=target-t09`; never start the app; never delete files; no git writes; do not read `.env`; no skipped tests; no network.

## Handoff
Changed files; Red output; final counts + BUILD line; an example assembled message for a day-15 return; contradictions.
