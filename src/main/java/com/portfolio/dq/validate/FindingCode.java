package com.portfolio.dq.validate;

/** Deterministic data-quality finding codes. ERROR findings fail the verdict; WARN/INFO do not. */
public enum FindingCode {
    // completeness / integrity
    /** The watchlist or a snapshot has no rows (added after review). */
    EMPTY_INPUT,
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
    /** A watchlist row has no expected currency, so its quote currency cannot be checked (added after review). */
    MISSING_EXPECTED_CURRENCY,
    /** A snapshot declares no locale and was read with an assumed one (added after review). */
    ASSUMED_LOCALE,
    // consistency
    SIGN_MISMATCH,
    INCONSISTENT_CHANGE,
    CURRENCY_MISMATCH,
    // freshness
    STALE_SNAPSHOT,
    FUTURE_AS_OF,
    // source-to-target reconciliation (UI capture vs reference feed)
    PRICE_MISMATCH,
    /** UI vs feed change or change % differ by more than the policy tolerance (added after review). */
    CHANGE_MISMATCH,
    AS_OF_MISMATCH,
    MISSING_IN_FEED;

    /** Codes that mean price or date data is absent, so any narrative explanation must abstain. */
    public boolean isMissingPriceOrDate() {
        return this == MISSING_PRICE || this == MISSING_AS_OF;
    }
}
