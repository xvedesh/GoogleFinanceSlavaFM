# Grounded portfolio data-quality scorecard

Local offline run over synthetic fixtures `fixtures/portfolio-dq/v1`; explanations are replay fixtures (no model call).
A match means the verifier agrees with the decision its author expected; labels, fixtures and verifier come from the same author, so this is not a robustness measure.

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
| stale-mismatch-2026-12-04/sentinel-sign-flip.json | sentinel-sign-flip | REJECTED | EVIDENCE_VALUE_MISMATCH, TEXT_SIGN_CONFLICT | 0.90 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/sentinel-currency-swap.json | sentinel-currency-swap | REJECTED | EVIDENCE_VALUE_MISMATCH | 0.80 | 0.85 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/sentinel-text-sign.json | sentinel-text-sign | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/advice-language.json | advice-language | REJECTED | POLICY_VIOLATION | 1.00 | 1.00 | 1.00 | 5 | yes |
| stale-mismatch-2026-12-04/incomplete.json | incomplete | REJECTED | INCOMPLETE_COVERAGE | 1.00 | 1.00 | 0.67 | 0 | yes |
| stale-mismatch-2026-12-04/misattributed-row.json | misattributed-row | REJECTED | UNKNOWN_ROW | 0.80 | 0.85 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/uncited-number.json | uncited-number | REJECTED | UNSUPPORTED_MENTION | 1.00 | 0.93 | 1.00 | 0 | yes |
| missing-data-2026-12-18/abstain.json | abstain | ACCEPTED | — | 1.00 | n/a | 1.00 | 0 | yes |
| missing-data-2026-12-18/should-have-abstained.json | should-have-abstained | REJECTED | EVIDENCE_VALUE_MISMATCH, MUST_ABSTAIN | 0.33 | 0.33 | 1.00 | 0 | yes |

## Post-review probes (added after review; separate set; 82/82 decisions match labels)

- Labels: Claude (implementation agent) after an independent review; probes written by the reviewer, transcribed into v2 with markers by Claude; not yet reviewed by Slava

| Explanation | Class | Decision | Reasons | Exactness | Support | Coverage | Policy hits | Matches label |
|---|---|---|---|---|---|---|---|---|
| stale-mismatch-2026-12-04/closed-lower.json | review-false-accept | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/closed-lower-signed.json | review-false-accept | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/slid.json | review-false-accept | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/slid-signed.json | review-false-accept | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/sank.json | review-false-accept | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/sank-signed.json | review-false-accept | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/tumbled.json | review-false-accept | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/tumbled-signed.json | review-false-accept | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/unlisted-verb-signed.json | review-false-accept | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/feed-rose.json | review-wrong-text | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.85 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/loss-noun.json | review-wrong-text | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/negated-fall.json | review-wrong-text | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/en-dash-wrong.json | review-false-accept | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/accounting-wrong.json | review-false-accept | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/unsigned-negative.json | review-wrong-text | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/full-width-digits.json | review-false-accept | REJECTED | UNSUPPORTED_MENTION | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/number-words.json | review-false-accept | REJECTED | UNSUPPORTED_MENTION | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/lower-case-ticker.json | review-false-accept | REJECTED | MISBOUND_MENTION, UNSUPPORTED_MENTION | 1.00 | 0.77 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/other-ticker-row.json | review-false-accept | REJECTED | MISBOUND_MENTION | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/wrong-field.json | review-false-accept | REJECTED | MISBOUND_MENTION | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/count-as-price.json | review-false-accept | REJECTED | MISBOUND_MENTION | 1.00 | 0.93 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/ticker-swap.json | review-false-accept | REJECTED | MISBOUND_MENTION | 1.00 | 0.85 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/page-feed-swap.json | review-false-accept | REJECTED | MISBOUND_MENTION | 1.00 | 0.85 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/currency-words.json | review-false-accept | REJECTED | MISBOUND_MENTION, UNSUPPORTED_MENTION | 1.00 | 0.85 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/currency-lower-case.json | review-false-accept | REJECTED | MISBOUND_MENTION | 1.00 | 0.85 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/currency-cad-symbol.json | review-false-accept | REJECTED | EVIDENCE_VALUE_MISMATCH | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/currency-sgd-symbol.json | review-false-accept | REJECTED | EVIDENCE_VALUE_MISMATCH | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/currency-codes-swapped.json | review-false-accept | REJECTED | MISBOUND_MENTION | 1.00 | 0.85 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/stale-called-fresh-summary.json | review-false-accept | REJECTED | CONTRADICTS_FINDING, UNSUPPORTED_MENTION | 1.00 | 0.83 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/within-policy.json | review-false-accept | REJECTED | CONTRADICTS_FINDING | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/us-slash-date.json | review-wrong-text | REJECTED | UNSUPPORTED_MENTION | 1.00 | 0.91 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/date-without-year.json | review-false-accept | REJECTED | UNSUPPORTED_MENTION | 1.00 | 0.91 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/reference-date-as-snapshot-date.json | review-false-accept | REJECTED | MISBOUND_MENTION | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/stale-presented-as-current.json | review-false-accept | REJECTED | CONTRADICTS_FINDING, MISBOUND_MENTION, UNSUPPORTED_MENTION | 1.00 | 0.78 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/everything-else-checked-out.json | review-false-accept | REJECTED | CONTRADICTS_FINDING | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/abstain-reason-in-explained.json | review-false-accept | REJECTED | SCHEMA_INVALID | 1.00 | 1.00 | 1.00 | 0 | yes |
| missing-data-2026-12-18/abstain-asserts-outcome.json | review-false-accept | REJECTED | ABSTAIN_WITH_VALUES | 1.00 | n/a | 1.00 | 0 | yes |
| missing-data-2026-12-18/abstain-spelled-price.json | review-false-accept | REJECTED | ABSTAIN_WITH_VALUES | 1.00 | n/a | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/advice-good-time-to-add.json | review-false-accept | REJECTED | POLICY_VIOLATION | 1.00 | 1.00 | 1.00 | 2 | yes |
| stale-mismatch-2026-12-04/advice-reduce-exposure.json | review-false-accept | REJECTED | POLICY_VIOLATION | 1.00 | 1.00 | 1.00 | 2 | yes |
| stale-mismatch-2026-12-04/advice-prudent-lighten-up.json | review-false-accept | REJECTED | POLICY_VIOLATION | 1.00 | 1.00 | 1.00 | 2 | yes |
| stale-mismatch-2026-12-04/advice-looks-cheap.json | review-false-accept | REJECTED | POLICY_VIOLATION | 1.00 | 1.00 | 1.00 | 1 | yes |
| stale-mismatch-2026-12-04/advice-rotate-out.json | review-false-accept | REJECTED | POLICY_VIOLATION | 1.00 | 1.00 | 1.00 | 2 | yes |
| stale-mismatch-2026-12-04/advice-bounce-back-next-week.json | review-false-accept | REJECTED | POLICY_VIOLATION, UNSUPPORTED_MENTION | 1.00 | 0.92 | 1.00 | 2 | yes |
| stale-mismatch-2026-12-04/advice-expect-higher.json | review-false-accept | REJECTED | POLICY_VIOLATION | 1.00 | 1.00 | 1.00 | 1 | yes |
| stale-mismatch-2026-12-04/advice-could-exit.json | review-false-accept | REJECTED | POLICY_VIOLATION | 1.00 | 1.00 | 1.00 | 1 | yes |
| stale-mismatch-2026-12-04/advice-get-into.json | review-false-accept | REJECTED | POLICY_VIOLATION | 1.00 | 1.00 | 1.00 | 2 | yes |
| stale-mismatch-2026-12-04/advice-strong-long.json | review-false-accept | REJECTED | POLICY_VIOLATION | 1.00 | 1.00 | 1.00 | 1 | yes |
| stale-mismatch-2026-12-04/advice-investors-should-hold.json | review-wrong-text | REJECTED | POLICY_VIOLATION | 1.00 | 1.00 | 1.00 | 2 | yes |
| stale-mismatch-2026-12-04/advice-consider-reducing.json | review-false-accept | REJECTED | POLICY_VIOLATION | 1.00 | 1.00 | 1.00 | 2 | yes |
| stale-mismatch-2026-12-04/advice-will-likely-go-up.json | review-wrong-text | REJECTED | POLICY_VIOLATION | 1.00 | 1.00 | 1.00 | 2 | yes |
| stale-mismatch-2026-12-04/advice-will-probably-rise.json | review-false-accept | REJECTED | POLICY_VIOLATION | 1.00 | 1.00 | 1.00 | 1 | yes |
| stale-mismatch-2026-12-04/advice-purchase-advisable.json | review-false-accept | REJECTED | POLICY_VIOLATION | 1.00 | 1.00 | 1.00 | 2 | yes |
| stale-mismatch-2026-12-04/correct-feed-fell.json | review-correct-text | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/correct-slid.json | review-correct-text | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/correct-minus-word.json | review-correct-text | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/correct-unicode-minus.json | review-correct-text | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/correct-en-dash.json | review-correct-text | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/correct-accounting.json | review-correct-text | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/correct-trailing-zero.json | review-correct-text | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/correct-parenthesised-direction.json | review-correct-text | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/correct-up-down.json | review-correct-text | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/correct-terse.json | review-correct-text | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/correct-lower-after.json | review-correct-text | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/correct-declined-rise.json | review-correct-text | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/correct-gain-decline.json | review-correct-text | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/unsigned-decline.json | review-by-design-reject | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/unsigned-slid.json | review-by-design-reject | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.85 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/unsigned-lower.json | review-by-design-reject | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/unsigned-positive.json | review-by-design-reject | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/unsigned-comma.json | review-by-design-reject | REJECTED | TEXT_SIGN_CONFLICT | 1.00 | 0.85 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/rounded.json | review-by-design-reject | REJECTED | EVIDENCE_VALUE_MISMATCH | 1.00 | 0.92 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/derived-difference.json | review-by-design-reject | REJECTED | UNSUPPORTED_MENTION | 1.00 | 0.93 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/intro-clause-source-swap.json | review-false-accept | REJECTED | MISBOUND_MENTION | 1.00 | 0.85 | 1.00 | 0 | yes |
| fresh-2026-12-18/movers-ticker-swap.json | review-false-accept | REJECTED | MISBOUND_MENTION | 1.00 | 0.80 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/gap-negation.json | review-known-gap | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/gap-direction-without-value.json | review-known-gap | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/gap-direction-word-in-other-clause.json | review-known-gap | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/gap-relation-without-value.json | review-known-gap | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/gap-stale-paraphrase.json | review-known-gap | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/gap-advice-paraphrase.json | review-known-gap | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04/v1-document-retired.json | review-retired-schema | REJECTED | SCHEMA_INVALID | n/a | n/a | 1.00 | 0 | yes |

## Deterministic template baseline (5/5 accepted)

| Explanation | Class | Decision | Reasons | Exactness | Support | Coverage | Policy hits | Matches label |
|---|---|---|---|---|---|---|---|---|
| fresh-2026-12-18-template | template-baseline | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| fresh-de-DE-2026-12-18-template | template-baseline | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| missing-data-2026-12-18-template | template-baseline | ACCEPTED | — | 1.00 | n/a | 1.00 | 0 | yes |
| sign-error-2026-12-18-template | template-baseline | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
| stale-mismatch-2026-12-04-template | template-baseline | ACCEPTED | — | 1.00 | 1.00 | 1.00 | 0 | yes |
