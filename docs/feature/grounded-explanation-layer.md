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

## Explanation schema `grounded-explanation/v1`

`status` (`EXPLAINED` | `ABSTAIN`), `summary`, `claims[]` (each: `claim_id`, `about` = a finding code or
`NO_FINDINGS`, `text`, `citations[]` of `{row_id, field, value}`), `missing_evidence[]` (for abstentions) and
`provenance` (`producer`, `authored_by`, `authored_on`, `model_call`, `note`). The reader is strict: unknown fields
at any level are rejected, and so is a wrong `schema_version`.

## Verifier checks (in this order of importance)

| Reason code | Rule |
|---|---|
| `EVIDENCE_VALUE_MISMATCH` | A cited value must equal the evidence exactly: numbers by value with the sign (`2.2` = `2.20`, `2.11` ≠ `-2.11`), currencies as upper-case ISO codes, dates as ISO `yyyy-MM-dd`. The detail names the row, the field, both values and the source locator. |
| `UNKNOWN_ROW`, `UNKNOWN_FIELD` | The cited row and field must exist in this case. |
| `CLAIM_NOT_ANCHORED` | A claim about finding code X must cite at least one row of a finding with code X (or `REPORT.verdict` for `NO_FINDINGS`). |
| `UNKNOWN_FINDING` | A claim may only be about a finding code the report contains. `NO_FINDINGS` is allowed only on a report with no errors. |
| `UNSUPPORTED_MENTION` | Every ticker, date, number and currency in a claim's text must be among that claim's cited values. The summary is checked against all citations. |
| `TEXT_SIGN_CONFLICT` | A negative value must be written with a minus sign or next to a falling word ("fell", "down", ...). A positive value must not be described as falling. |
| `INCOMPLETE_COVERAGE` | Every ERROR finding must be explained. An abstention must list every missing price/as-of field. |
| `MUST_ABSTAIN`, `ABSTAIN_WITH_VALUES`, `UNNECESSARY_ABSTAIN`, `ABSTAIN_EVIDENCE_INVALID` | If a price or the as-of date is missing or unparseable, the explanation must abstain and state no values. Otherwise it must not abstain. |
| `POLICY_VIOLATION` | No recommendations, valuations, forecasts or trading language (`AdvicePolicy` deny-list: buy/sell, price target, undervalued, outperform, will rise, rebound, entry point, stop loss, ...). |
| `CASE_MISMATCH`, `SCHEMA_INVALID` | An explanation for another case, or one that does not parse. |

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
| Replay fixtures (`fixtures/portfolio-dq/v1/explanations`) | 11 explanations written by hand in this session to exercise each rule: 3 accepted (2 grounded, 1 abstain) and 8 rejected (3 sentinels, advice, incomplete, wrong row, uncited number, should-have-abstained). `model_call: false`. | run locally |
| `TemplateExplainer` | Deterministic baseline built from the report alone. It shows that a correct explanation is always possible without a model. | accepted for 5/5 cases |
| Live model | `ExplanationPromptBuilder` builds the prompt from the report and evidence only (labels are never included). `LiveLaneConfig` reads bounded opt-in settings (`AI_EVAL_LIVE=1`, `AI_EVAL_PROVIDER`, `AI_EVAL_MODEL`, `AI_EVAL_MAX_CALLS` 1–50, `AI_EVAL_MAX_TOKENS` 1–4000). No client is bundled, and no credential variable is read. | not run — awaiting Slava's approval for model spend |

Labels (`explanations/labels.json`) were written by the implementation agent (Claude) in this session and have
not yet been reviewed by Slava.

## Limits

- The checks are lexical and value-based. They prove that the cited numbers, signs, currencies, dates and tickers
  are real. They do not prove that the prose reasons correctly about those values. For example, a claim could cite
  correct values and still describe their relation loosely.
- `AdvicePolicy` is a deny-list. A paraphrase that avoids every listed phrase would pass. It is a guard against
  the common phrasing, and it does not judge whether something is financial advice.
- Direction words are read only in the same clause, shortly before an unsigned number.
- The synthetic dataset is small (5 cases, 11 explanations). The rates above are a regression check, not a
  measured accuracy.
