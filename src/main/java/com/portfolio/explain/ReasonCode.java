package com.portfolio.explain;

/** Why an explanation was rejected. Any reason rejects it; there is no partial acceptance. */
public enum ReasonCode {
    /**
     * Document does not follow grounded-explanation/v2 (unknown field, wrong type, bad status, the retired v1 schema,
     * or an abstain_reason / missing_evidence on an EXPLAINED document).
     */
    SCHEMA_INVALID,
    /** Explains a different case than the report. */
    CASE_MISMATCH,
    /** Claim is "about" a finding code the report does not contain (or NO_FINDINGS on a failing report). */
    UNKNOWN_FINDING,
    /** Cites a row id that is not in this case's evidence. */
    UNKNOWN_ROW,
    /** Cites a field the row does not have. */
    UNKNOWN_FIELD,
    /** A cited value, or a value stated in the text, differs from the evidence it points to (typed comparison). */
    EVIDENCE_VALUE_MISMATCH,
    /** Claim has no citations, or none of them belongs to the finding it is about. */
    CLAIM_NOT_ANCHORED,
    /**
     * Text states a ticker, date, number or currency without an evidence marker, or in a form that cannot be checked
     * exactly (number words, non-ASCII digits, a date without a year, an ambiguous currency such as "$" or "dollars").
     */
    UNSUPPORTED_MENTION,
    /**
     * Text states a value with the wrong sign, a change value without an explicit sign, a direction word that
     * contradicts the evidence, or an unrecognised word right next to a change value.
     */
    TEXT_SIGN_CONFLICT,
    /** Investment recommendation, forecast or trading language. */
    POLICY_VIOLATION,
    /** A price or the as-of date is missing, but the explanation did not abstain. */
    MUST_ABSTAIN,
    /** Abstention that still states claims, values, direction words or outcome assertions ("all prices are correct"). */
    ABSTAIN_WITH_VALUES,
    /** Abstention whose missing-evidence list is empty or points at evidence that is present. */
    ABSTAIN_EVIDENCE_INVALID,
    /** Abstained although nothing required is missing. */
    UNNECESSARY_ABSTAIN,
    /** An ERROR finding (or a required missing value) is not covered. */
    INCOMPLETE_COVERAGE,
    /**
     * Added after review: an inline evidence marker that follows no stated fact, is not in the claim's citations, or a
     * citation that no marker uses.
     */
    MARKER_INVALID,
    /**
     * Added after review: a marked value is stated about the wrong thing: another ticker than the row's, another source
     * (page, feed, watchlist) than the row's, a field type that does not fit the wording (a "%" value on a non-percent
     * field, "dated" on the reference date, a count used as a money amount), or a row outside the finding.
     */
    MISBOUND_MENTION,
    /**
     * Added after review: the text contradicts the finding it explains ("the data is current" for a stale snapshot,
     * "everything else checked out" in a failing report, "failed" in a passing one).
     */
    CONTRADICTS_FINDING
}
