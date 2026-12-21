package com.portfolio.dq.model;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * One quote row exactly as a source displayed it (UI text or feed value), before any parsing.
 * Keeping raw strings here is what separates "reading the page" from "comparing the data".
 */
public final class RawQuote {

    private final String rowId;
    private final String symbol;
    private final String name;
    private final String price;
    private final String currency;
    private final String change;
    private final String changePercent;
    private final String direction;
    private final SourceRef source;

    public RawQuote(String rowId, String symbol, String name, String price, String currency,
                    String change, String changePercent, String direction, SourceRef source) {
        this.rowId = Objects.requireNonNull(rowId, "rowId");
        this.symbol = symbol;
        this.name = name;
        this.price = price;
        this.currency = currency;
        this.change = change;
        this.changePercent = changePercent;
        this.direction = direction;
        this.source = Objects.requireNonNull(source, "source");
    }

    public String rowId() { return rowId; }
    public String symbol() { return symbol; }
    public String name() { return name; }
    /** Displayed price, e.g. "$1,234.50" or "1.234,50 €"; feeds give a canonical number. */
    public String price() { return price; }
    /** Explicit currency field (feeds); UI rows usually carry the currency inside {@link #price()}. */
    public String currency() { return currency; }
    public String change() { return change; }
    public String changePercent() { return changePercent; }
    /** Optional direction cue shown by the source ("up", "down", "flat"). */
    public String direction() { return direction; }
    public SourceRef source() { return source; }

    /** Stable field view used for golden-capture comparison and JSON output. */
    public Map<String, String> fields() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("row_id", rowId);
        m.put("symbol", symbol);
        m.put("name", name);
        m.put("price", price);
        m.put("currency", currency);
        m.put("change", change);
        m.put("change_percent", changePercent);
        m.put("direction", direction);
        return m;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof RawQuote)) return false;
        return fields().equals(((RawQuote) o).fields());
    }

    @Override
    public int hashCode() {
        return fields().hashCode();
    }

    @Override
    public String toString() {
        return fields().toString();
    }
}
