package com.portfolio.dq.validate;

/** Deterministic data-quality finding codes. ERROR findings fail the verdict; WARN/INFO do not. */
public enum FindingCode {
    // completeness / integrity
    MISSING_SYMBOL,
    DUPLICATE_TICKER,
    MISSING_EXPECTED_TICKER,
    UNEXPECTED_TICKER,
    MISSING_PRICE,
    MISSING_CHANGE,
    MISSING_AS_OF,
    UNPARSEABLE_VALUE,
    UNKNOWN_CURRENCY,
    NON_POSITIVE_PRICE,
    // consistency
    SIGN_MISMATCH,
    INCONSISTENT_CHANGE,
    CURRENCY_MISMATCH,
    // freshness
    STALE_SNAPSHOT,
    FUTURE_AS_OF,
    // source-to-target reconciliation (UI capture vs reference feed)
    PRICE_MISMATCH,
    AS_OF_MISMATCH,
    MISSING_IN_FEED;

    /** Codes that mean price or date data is absent, so any narrative explanation must abstain. */
    public boolean isMissingPriceOrDate() {
        return this == MISSING_PRICE || this == MISSING_AS_OF;
    }
}
