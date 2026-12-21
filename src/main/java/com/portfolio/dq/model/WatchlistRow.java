package com.portfolio.dq.model;

import java.time.LocalDate;
import java.util.Objects;

/** One expected portfolio/watchlist row read from a controlled Excel or CSV fixture. */
public final class WatchlistRow {

    private final String rowId;
    private final String symbol;
    private final String expectedCurrency;
    private final LocalDate addedOn;
    private final SourceRef source;

    public WatchlistRow(String rowId, String symbol, String expectedCurrency, LocalDate addedOn, SourceRef source) {
        this.rowId = Objects.requireNonNull(rowId, "rowId");
        this.symbol = symbol;
        this.expectedCurrency = expectedCurrency;
        this.addedOn = addedOn;
        this.source = Objects.requireNonNull(source, "source");
    }

    public String rowId() {
        return rowId;
    }

    /** Symbol exactly as written in the fixture (may be blank: reported as MISSING_SYMBOL). */
    public String symbol() {
        return symbol;
    }

    /** ISO-4217 code or null when the fixture does not declare one. */
    public String expectedCurrency() {
        return expectedCurrency;
    }

    public LocalDate addedOn() {
        return addedOn;
    }

    public SourceRef source() {
        return source;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof WatchlistRow)) return false;
        WatchlistRow other = (WatchlistRow) o;
        return rowId.equals(other.rowId) && Objects.equals(symbol, other.symbol)
                && Objects.equals(expectedCurrency, other.expectedCurrency) && Objects.equals(addedOn, other.addedOn);
    }

    @Override
    public int hashCode() {
        return Objects.hash(rowId, symbol, expectedCurrency, addedOn);
    }

    @Override
    public String toString() {
        return rowId + "{" + symbol + ", " + expectedCurrency + ", " + addedOn + "}";
    }
}
