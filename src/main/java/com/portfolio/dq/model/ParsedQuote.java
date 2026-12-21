package com.portfolio.dq.model;

import java.math.BigDecimal;
import java.util.Objects;

/** A quote row after locale-aware parsing; every field keeps its parse status so missing and invalid stay distinct. */
public final class ParsedQuote {

    private final RawQuote raw;
    private final ParsedValue<BigDecimal> price;
    private final ParsedValue<String> currency;
    private final ParsedValue<BigDecimal> change;
    private final ParsedValue<BigDecimal> changePercent;
    private final ParsedValue<Direction> directionCue;

    public ParsedQuote(RawQuote raw, ParsedValue<BigDecimal> price, ParsedValue<String> currency,
                       ParsedValue<BigDecimal> change, ParsedValue<BigDecimal> changePercent,
                       ParsedValue<Direction> directionCue) {
        this.raw = Objects.requireNonNull(raw, "raw");
        this.price = Objects.requireNonNull(price, "price");
        this.currency = Objects.requireNonNull(currency, "currency");
        this.change = Objects.requireNonNull(change, "change");
        this.changePercent = Objects.requireNonNull(changePercent, "changePercent");
        this.directionCue = Objects.requireNonNull(directionCue, "directionCue");
    }

    public RawQuote raw() { return raw; }
    public String rowId() { return raw.rowId(); }
    public String symbol() { return raw.symbol(); }
    public ParsedValue<BigDecimal> price() { return price; }
    public ParsedValue<String> currency() { return currency; }
    public ParsedValue<BigDecimal> change() { return change; }
    public ParsedValue<BigDecimal> changePercent() { return changePercent; }
    public ParsedValue<Direction> directionCue() { return directionCue; }
}
