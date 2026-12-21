# Grounded Portfolio Data Quality — fixture dataset v1

**Everything here is synthetic.** Tickers (`SYN-*`), company names, prices, changes and dates are fictional
values authored on 2026-12-21 for this repository's tests. They are not real market data and not financial
records. The HTML pages are self-made: they mimic only the structure the existing `GoogleFinance` page object
reads (`aria-labelledby='smart-watchlist-title'`, `SxcTic` rows, `COaKTb` symbols, `+` text) and add
repo-defined `data-qa` / `data-row-id` hooks for the typed fields. They are not copies of any provider's page.

| Path | What it is |
|---|---|
| `watchlists/*.csv`, `watchlists/watchlist-synthetic.xlsx` | Expected watchlist (row_id, symbol, currency, added_on). The `.xlsx` is generated from its CSV twin by `com.portfolio.fixtures.WatchlistWorkbookGenerator` (date cells displayed as `dd-mmm-yyyy`). |
| `cases/<case-id>/snapshot.html` | Synthetic page the Selenium page object reads in the `ui-snapshot` lane (`file://`, headless Chrome). |
| `cases/<case-id>/ui-capture.json` | Golden capture: the exact typed snapshot `com.readers.GoogleFinanceSnapshotReader` produces from `snapshot.html`. The browser lane asserts equality; the offline lanes use it. |
| `cases/<case-id>/feed.json` | Independent reference feed (canonical numbers, explicit ISO currency) for UI-vs-feed reconciliation. |
| `cases/<case-id>/case.json` | Policy (reference date, staleness limit, tolerances) and **labels** (expected verdict and error codes). Labels are read only by tests and scorers. |
| `ui-only/no-lang.html` | Added after review (R-10): the fresh page without `<html lang>`. The reader must record the assumed locale, and the gate reports `ASSUMED_LOCALE`. |
| `ui-only/scope-leak.html` | Page with a second section outside the suggestions region, used to show the legacy positive-dynamic XPath is not scoped. |
| `explanations/<case-id>/*.json` | **Replay** explanations (schema `grounded-explanation/v2`: every stated value carries an inline `[ROW.field]` marker), written in this session to exercise the evidence verifier: grounded, sentinel numeric errors, advice language, incomplete, wrong row, unmarked number, abstain. None is the output of a model call (`provenance.model_call: false`). |
| `explanations/labels.json` | Expected verifier decision and reason codes per replay explanation. Labelled by the implementation agent (Claude) in this session; not yet reviewed by Slava. Agreement with these labels is a regression check, not a robustness measure. |
| `explanations-review/<case-id>/*.json` + `labels.json` | **Added after an independent review.** 82 labelled probes, a separate set: the reviewer's false accepts and correct texts transcribed into v2, a few variants added while fixing them, and 6 `review-known-gap` documents that are wrong but still accepted (stated limits). Each description records the v1 decision at `7e319a5`. |

Every row has a stable `row_id`; findings and explanations cite those ids, and each row keeps its source file and
locator (CSV line, workbook row, JSON path) so a cited value can be traced back to the exact fixture row.

| Case | Expected verdict | Expected ERROR codes |
|---|---|---|
| `fresh-2026-12-18` | PASS | — (age 3 days equals the 3-day limit) |
| `fresh-de-DE-2026-12-18` | PASS | — (de-DE formatting parses to the canonical feed values) |
| `stale-mismatch-2026-12-04` | FAIL | STALE_SNAPSHOT, CURRENCY_MISMATCH, SIGN_MISMATCH |
| `missing-data-2026-12-18` | FAIL | DUPLICATE_TICKER, MISSING_AS_OF, MISSING_PRICE, MISSING_CHANGE |
| `sign-error-2026-12-18` | FAIL | SIGN_MISMATCH ×2 |

| Replay explanation | Expected decision | Expected reasons |
|---|---|---|
| `fresh-2026-12-18/grounded` | ACCEPTED | — |
| `stale-mismatch-2026-12-04/grounded` | ACCEPTED | — |
| `stale-mismatch-2026-12-04/sentinel-sign-flip` | REJECTED | EVIDENCE_VALUE_MISMATCH, TEXT_SIGN_CONFLICT (feed change % cited and stated as +2.11, evidence -2.11) |
| `stale-mismatch-2026-12-04/sentinel-currency-swap` | REJECTED | EVIDENCE_VALUE_MISMATCH (EUR/USD swapped) |
| `stale-mismatch-2026-12-04/sentinel-text-sign` | REJECTED | TEXT_SIGN_CONFLICT (the text drops the minus sign) |
| `stale-mismatch-2026-12-04/advice-language` | REJECTED | POLICY_VIOLATION |
| `stale-mismatch-2026-12-04/incomplete` | REJECTED | INCOMPLETE_COVERAGE |
| `stale-mismatch-2026-12-04/misattributed-row` | REJECTED | UNKNOWN_ROW |
| `stale-mismatch-2026-12-04/uncited-number` | REJECTED | UNSUPPORTED_MENTION |
| `missing-data-2026-12-18/abstain` | ACCEPTED | — |
| `missing-data-2026-12-18/should-have-abstained` | REJECTED | EVIDENCE_VALUE_MISMATCH, MUST_ABSTAIN |

Changing any value here is a dataset change: bump the folder version (`v2`) rather than editing `v1` in place.
Exception, recorded here: after the review the explanation documents were rewritten in place to the v2 explanation
schema, and two fixtures were added: `ui-only/no-lang.html` (data gate) and `explanations-review/` (explanation
probes). No case input value changed. The v1 explanation documents are in git history at `7e319a5`.
