# Grounded explanation layer (Task 2)

An advisory layer that explains data-quality findings that have **already been computed**, and checks that
every explanation is grounded in the evidence. The deterministic validator (`com.portfolio.dq.validate`) decides
PASS/FAIL first. The explanation layer can only accept or reject an explanation. It never changes a verdict,
and no code path takes an explanation as input to `PortfolioDataValidator`.

```text
fixtures (watchlist CSV/XLSX, UI capture, feed JSON, policy)
   -> PortfolioDataValidator -> ValidationReport (verdict + findings F-xx, each citing row ids)
   -> EvidenceIndex (every citable value as a typed row with its source locator)
   -> explanation (replay fixture | TemplateExplainer | [live model: not run])
   -> ExplanationVerifier -> ACCEPTED / REJECTED + reason codes + metrics
```

## Evidence: row-level provenance

`EvidenceIndex` turns a report into rows that can be cited. Every row keeps the locator of the fixture value it
came from:

| Row ids | Fields | Source example |
|---|---|---|
| `WL-01..` | symbol, currency, added_on | `watchlist-synthetic.csv#line 6` |
| `UI-S-00` / `FD-S-00` (snapshot meta) | snapshot_id, locale, as_of | `ui-capture.json#$` |
| `UI-S-01..` / `FD-S-01..` (quote rows) | symbol, name, price, currency, change, change_percent, direction | `feed.json#$.rows[3]` |
| `POLICY` | reference_date, max_age_days, price_tolerance, percent_tolerance | `case.json#policy` |
| `F-01..` (one per finding) | code, severity, symbol, expected, actual + typed facts (e.g. `age_days`, `ui_change_percent`) | `validator (evidence [UI-S-04, FD-S-04])` |
| `REPORT` | verdict, error/warning counts, watchlist/present/missing counts, ui_age_days | `validator` |

Values are typed: decimal, integer, ISO date, ISO currency, symbol or text. A missing or unparseable value is
stored as *missing*. It is never stored as 0 or as an empty string.

## Explanation schema `grounded-explanation/v2`

`status` (`EXPLAINED` | `ABSTAIN`), `summary`, `claims[]` (each: `claim_id`, `about` = a finding code or
`NO_FINDINGS`, `text`, `citations[]` of `{row_id, field, value}`), `missing_evidence[]` and `abstain_reason` (for
abstentions only) and `provenance` (`producer`, `authored_by`, `authored_on`, `model_call`, `note`). The reader is
strict: unknown fields at any level are rejected, and so is a wrong `schema_version`.

**Inline markers (v2, added after the independent review).** Every ticker, date, number and currency stated in a
text is followed by the marker of the evidence value it states:

```text
SYN-DLTA [UI-S-04.symbol] shows a change of +2.20% [UI-S-04.change_percent] on the page, while the reference
feed shows -2.11% [FD-S-04.change_percent] for the same day.
```

v1 documents (citations listed per claim, with no link from a stated value to one row) are rejected as retired:
in v1 a stated value only had to equal *some* citation of the claim, so a correct number could be told about the
wrong ticker, source or field. The reviewer's probes showed this (see "Post-review probe set" below).

## Verifier checks

| Reason code | Rule |
|---|---|
| `EVIDENCE_VALUE_MISMATCH` | A cited value, and a value stated in the text, must equal the marked evidence exactly: numbers by value with the sign (`2.2` = `2.20`, `2.11` ≠ `-2.11`), currencies as ISO codes, dates as ISO dates, tickers case-insensitively. The detail names the row, the field, both values and the source locator. |
| `UNKNOWN_ROW`, `UNKNOWN_FIELD` | The cited row and field must exist in this case. |
| `MARKER_INVALID` | Each marker follows a stated fact and is among the claim's citations, and each citation is used by a marker. |
| `UNSUPPORTED_MENTION` | Every ticker, date, number and currency in a text has a marker. Forms that cannot be checked exactly are rejected: number words ("nine percent"), non-ASCII digits, a date without a year, numeric or relative dates, ambiguous currencies (`$`, "dollars", `¥`, "kr"). ISO codes are read in any case; currency words and symbols (`€`, `C$`, "euros") are mapped to codes. |
| `MISBOUND_MENTION` | The marked value fits the wording: a `%` value marks a percent field (and a percent field needs `%`), "N days" marks a `*_days` field, an amount next to a currency marks a price/change field, "dated"/"as of" marks `as_of`, "reference date" marks `reference_date`. For quote and watchlist rows, the nearest ticker in the sentence is the row's ticker, and a source word in the clause (page/screen/displayed, feed, watchlist/expects) is the row's source. A claim may not use quote rows of other tickers than its finding's. |
| `TEXT_SIGN_CONFLICT` | A non-zero change value carries an explicit sign (`+`, `-`, any Unicode dash or minus, or accounting `(2.20)`). Direction words in the clause of a change value (on either side; 60 listed word stems such as fell, slid, sank, tumbled, lower, decline, rose, gained) must agree with the evidence sign. A word right next to a change value that is neither neutral nor a listed direction word is rejected ("nosedived 2.20%"). |
| `CONTRADICTS_FINDING` | The text may not contradict its finding: "current", "fresh", "within the limit" for a stale or future snapshot; "checked out", "correct", "consistent" in an ERROR claim or the summary of a failing report; "failed", "mismatch", "stale" for a passing report. |
| `CLAIM_NOT_ANCHORED` | A claim about finding code X must mark at least one value of a finding with code X or of that finding's evidence rows (`REPORT` values for `NO_FINDINGS`). |
| `UNKNOWN_FINDING` | A claim may only be about a finding code the report contains. `NO_FINDINGS` is allowed only on a report with no errors. |
| `INCOMPLETE_COVERAGE` | Every ERROR finding must be explained. An abstention must list every missing price/as-of field. |
| `MUST_ABSTAIN`, `ABSTAIN_WITH_VALUES`, `UNNECESSARY_ABSTAIN`, `ABSTAIN_EVIDENCE_INVALID` | If a price or the as-of date is missing or unparseable, the explanation must abstain. The summary and `abstain_reason` of an abstention may state no values, direction words or outcomes ("all prices are present and correct"). Otherwise the explanation must not abstain. |
| `POLICY_VIOLATION` | `AdvicePolicy` deny-list: recommendations, valuations, forecasts and trading language (buy/sell, price target, undervalued, "will probably rise", "should bounce back next week", "we expect ... to", "consider reducing exposure", "a good time to add", ...). |
| `CASE_MISMATCH`, `SCHEMA_INVALID` | An explanation for another case, one that does not parse, a retired v1 document, or an `EXPLAINED` document with an `abstain_reason` or `missing_evidence`. |

## What is checked and what is not

Checked: each stated ticker, date, number and currency is tied to one evidence value, and that value matches
exactly, with its sign, and fits the ticker, source and field type the sentence gives it. Listed direction
words near a change value must agree with its sign. Listed contradiction, outcome and advice phrases are
rejected. Every ERROR finding is covered.

Not checked (known gaps, each pinned by a labelled `review-known-gap` case that is still **accepted**):

- negation ("SYN-DLTA does not show +2.20% on the page");
- a direction or relation stated without a value ("SYN-DLTA fell", "the same currency as the watchlist"), or a
  direction word outside the clause of the value;
- paraphrases outside the word lists ("perfectly usable" for a stale snapshot, advice in new wording);
- whether the reasoning in the prose is sound.

So the gate blocks a wrong value, sign, ticker, source or field tied to its evidence. It does **not** make every
fluent but wrong explanation impossible.

## Metrics (measured before any rubric)

- **Structured exactness**: exact citations / all citations.
- **Evidence support**: supported mentions / all extracted mentions (n/a when the text has none).
- **Finding coverage**: explained ERROR findings / all ERROR findings.
- **Policy hits**: number of denied phrases.

These metrics are reported in the scorecard. The gate is the list of reason codes: a single reason rejects the
explanation. An LLM rubric score (fluency, helpfulness) would only be advisory and is not run, because no live
judge is configured.

## Producers and provenance

| Producer | What it is | Status |
|---|---|---|
| Replay fixtures (`fixtures/portfolio-dq/v1/explanations`) | 11 explanations written in this repository to exercise each rule: 3 accepted (2 grounded, 1 abstain) and 8 rejected (3 sentinels, advice, incomplete, wrong row, uncited number, should-have-abstained). Rewritten in v2 after the review. `model_call: false`. | run locally |
| Post-review probes (`fixtures/portfolio-dq/v1/explanations-review`) | 82 labelled documents, a separate set (see below). | run locally |
| `TemplateExplainer` | Deterministic baseline built from the report alone. It shows that a correct explanation is possible without a model. | accepted for 5/5 cases, and for 11 synthetic reports covering every explained ERROR code (`TemplateCoverageTest`) |
| Live model | `ExplanationPromptBuilder` builds the prompt from the report and evidence only (labels are never included). `LiveLaneConfig` reads bounded opt-in settings (`AI_EVAL_LIVE=1`, `AI_EVAL_PROVIDER`, `AI_EVAL_MODEL`, `AI_EVAL_MAX_CALLS` 1–50, `AI_EVAL_MAX_TOKENS` 1–4000). No client is bundled, and no credential variable is read. | not run — awaiting Slava's approval for model spend |

Labels (`explanations/labels.json`), fixtures and verifier were written by the same agent (Claude) in the same
session, and each main fixture trips one rule. So "11/11 decisions match labels" shows agreement with the author's
expected decisions. It is a regression check, not a robustness measure. Slava has not reviewed the labels yet.

### Post-review probe set (added after review)

An independent review ran probes against v1 (each changed one claim of `stale-mismatch-2026-12-04/grounded.json`)
and found false accepts. Those probes, transcribed into v2 by Claude, plus a few added while fixing them, are kept as
a **separate labelled set** in `explanations-review/` and are reported apart from the main set:

| Class | Count | Meaning |
|---|---|---|
| `review-false-accept` | 48 | wrong text, now rejected: 45 were accepted by v1 at `7e319a5`, 3 are variants that were not run against v1 |
| `review-wrong-text` | 7 | wrong text that v1 already rejected |
| `review-correct-text` | 13 | correct text, accepted (v1 accepted 8 and rejected 5) |
| `review-by-design-reject` | 7 | correct prose that a stated rule rejects: an unsigned change value, a rounded value, a derived difference that no row holds |
| `review-known-gap` | 6 | wrong text that v2 still **accepts**; labelled ACCEPTED so the gap stays visible |
| `review-retired-schema` | 1 | the v1 document; rejected |

Each probe's description records the v1 decision at `7e319a5`. The probes were written knowing the v2 rules, so
82/82 again shows agreement with labels, not robustness against new wording.

## Limits

- The checks are lexical and value-based (see "What is checked and what is not"). They prove that each stated
  value is real and is tied to the right row, sign, ticker, source and field type. They do not prove that the prose
  reasons correctly about those values.
- `AdvicePolicy` is a deny-list. A paraphrase that avoids every listed phrase passes. It guards against common
  phrasing and does not judge whether something is financial advice.
- Some correct prose is rejected by design: an unsigned change value ("a 2.11% decline"), "$" without a currency
  code, number words. The prompt and the template tell a producer to write values in the checkable form.
- The synthetic dataset is small (5 cases, 11 main explanations, 82 post-review probes). The rates are a
  regression check, not a measured accuracy.
