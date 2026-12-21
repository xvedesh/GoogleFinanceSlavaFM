# Grounded portfolio data-quality scorecard

Local offline run over synthetic fixtures `fixtures/portfolio-dq/v1`; explanations are replay fixtures (no model call).

- Labels: Claude (implementation agent) in this session; not yet reviewed by Slava
- Live LLM lane: not run — awaiting Slava's approval for model spend
- Rubric: advisory LLM rubric scoring: not run (no live judge; deterministic checks are the gate)

## Data-quality verdicts (5/5 match labels)

| Case | Verdict | Error codes | Matches label |
|---|---|---|---|
| fresh-2026-12-18 | PASS | — | yes |
| fresh-de-DE-2026-12-18 | PASS | — | yes |
| missing-data-2026-12-18 | FAIL | DUPLICATE_TICKER, MISSING_AS_OF, MISSING_CHANGE, MISSING_PRICE | yes |
| sign-error-2026-12-18 | FAIL | SIGN_MISMATCH, SIGN_MISMATCH | yes |
| stale-mismatch-2026-12-04 | FAIL | CURRENCY_MISMATCH, SIGN_MISMATCH, STALE_SNAPSHOT | yes |

## Replay explanations (11/11 decisions match labels)

| Explanation | Class | Decision | Reasons | Exactness | Support | Coverage | Policy hits | Matches label |
|---|---|---|---|---|---|---|---|---|
| fresh-2026-12-18/grounded.json | grounded | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/grounded.json | grounded | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/sentinel-sign-flip.json | sentinel-sign-flip | REJECTED | EVIDENCE_VALUE_MISMATCH | 0.90 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/sentinel-currency-swap.json | sentinel-currency-swap | REJECTED | EVIDENCE_VALUE_MISMATCH | 0.80 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/sentinel-text-sign.json | sentinel-text-sign | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/advice-language.json | advice-language | REJECTED | POLICY_VIOLATION | 1.00 | 1.00 | 1.00 | 4 | yes |
| stale-mismatch-2026-12-04/incomplete.json | incomplete | REJECTED | INCOMPLETE_COVERAGE | 1.00 | 1.00 | 0.67 | 0 | yes |
| stale-mismatch-2026-12-04/misattributed-row.json | misattributed-row | REJECTED | UNKNOWN_ROW | 0.80 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/uncited-number.json | uncited-number | REJECTED | UNSUPPORTED_MENTION | 1.00 | 0.92 | 1.00 | 0 | yes |
| missing-data-2026-12-18/abstain.json | abstain | ACCEPTED | — | 1.00 | n/a | 1.00 | 0 | yes |
| missing-data-2026-12-18/should-have-abstained.json | should-have-abstained | REJECTED | EVIDENCE_VALUE_MISMATCH, MUST_ABSTAIN | 0.33 | 1.00 | 1.00 | 0 | yes |

## Deterministic template baseline (5/5 accepted)

| Explanation | Class | Decision | Reasons | Exactness | Support | Coverage | Policy hits | Matches label |
|---|---|---|---|---|---|---|---|---|
| fresh-2026-12-18-template | template-baseline | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| fresh-de-DE-2026-12-18-template | template-baseline | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| missing-data-2026-12-18-template | template-baseline | ACCEPTED | — | 1.00 | n/a | 1.00 | 0 | yes |
| sign-error-2026-12-18-template | template-baseline | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04-template | template-baseline | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
