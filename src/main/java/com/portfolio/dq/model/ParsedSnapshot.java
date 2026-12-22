package com.portfolio.dq.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** A snapshot after parsing with its declared locale. */
public final class ParsedSnapshot {

    private final MarketSnapshot raw;
    private final ParsedValue<LocalDate> asOf;
    private final List<ParsedQuote> quotes;

    public ParsedSnapshot(MarketSnapshot raw, ParsedValue<LocalDate> asOf, List<ParsedQuote> quotes) {
        this.raw = Objects.requireNonNull(raw, "raw");
        this.asOf = Objects.requireNonNull(asOf, "asOf");
        this.quotes = Collections.unmodifiableList(new ArrayList<>(quotes));
    }

    public MarketSnapshot raw() { return raw; }
    public String snapshotId() { return raw.snapshotId(); }
    public String metaRowId() { return raw.metaRowId(); }
    public ParsedValue<LocalDate> asOf() { return asOf; }
    public List<ParsedQuote> quotes() { return quotes; }
}
