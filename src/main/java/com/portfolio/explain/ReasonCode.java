package com.portfolio.explain;

/** Why an explanation was rejected. Any reason rejects it; there is no partial acceptance. */
public enum ReasonCode {
    /** Document does not follow grounded-explanation/v1 (unknown field, wrong type, bad status...). */
    SCHEMA_INVALID,
    /** Explains a different case than the report. */
    CASE_MISMATCH,
    /** Claim is "about" a finding code the report does not contain (or NO_FINDINGS on a failing report). */
    UNKNOWN_FINDING,
    /** Cites a row id that is not in this case's evidence. */
    UNKNOWN_ROW,
    /** Cites a field the row does not have. */
    UNKNOWN_FIELD,
    /** Cited value differs from the evidence (typed: sign, currency, date, number). */
    EVIDENCE_VALUE_MISMATCH,
    /** Claim has no citations, or none of them belongs to the finding it is about. */
    CLAIM_NOT_ANCHORED,
    /** Text states a ticker, date, number or currency that the claim does not cite. */
    UNSUPPORTED_MENTION,
    /** Text states a cited number with the wrong sign or direction word. */
    TEXT_SIGN_CONFLICT,
    /** Investment recommendation, forecast or trading language. */
    POLICY_VIOLATION,
    /** A price or the as-of date is missing, but the explanation did not abstain. */
    MUST_ABSTAIN,
    /** Abstention that still states claims or values. */
    ABSTAIN_WITH_VALUES,
    /** Abstention whose missing-evidence list is empty or points at evidence that is present. */
    ABSTAIN_EVIDENCE_INVALID,
    /** Abstained although nothing required is missing. */
    UNNECESSARY_ABSTAIN,
    /** An ERROR finding (or a required missing value) is not covered. */
    INCOMPLETE_COVERAGE
}
