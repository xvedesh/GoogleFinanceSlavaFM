package com.portfolio.dq;

import com.portfolio.dq.model.MarketSnapshot;
import com.portfolio.dq.model.RawQuote;
import com.portfolio.dq.model.SourceKind;
import com.portfolio.dq.model.SourceRef;
import com.portfolio.dq.model.WatchlistRow;
import com.portfolio.dq.validate.ValidationPolicy;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

/** Inline synthetic builders for unit tests (fictional SYN-* tickers). */
public final class TestData {

    public static final LocalDate REF = LocalDate.of(2026, 12, 21);

    private TestData() {
    }

    public static RawQuote ui(String rowId, String symbol, String price, String change, String pct, String direction) {
        return new RawQuote(rowId, symbol, null, price, null, change, pct, direction, new SourceRef("test", rowId));
    }

    public static RawQuote fd(String rowId, String symbol, String price, String currency, String change, String pct) {
        return new RawQuote(rowId, symbol, null, price, currency, change, pct, null, new SourceRef("test", rowId));
    }

    public static MarketSnapshot uiSnapshot(String locale, String asOf, RawQuote... rows) {
        return new MarketSnapshot("UI-T", SourceKind.UI_HTML_CAPTURE, "UI-T-00", locale, asOf, Arrays.asList(rows),
                new SourceRef("test", "$"));
    }

    public static MarketSnapshot feedSnapshot(String asOf, RawQuote... rows) {
        return new MarketSnapshot("FD-T", SourceKind.JSON_FEED, "FD-T-00", "und", asOf, Arrays.asList(rows),
                new SourceRef("test", "$"));
    }

    public static WatchlistRow wl(String rowId, String symbol, String currency) {
        return new WatchlistRow(rowId, symbol, currency, null, new SourceRef("test", rowId));
    }

    public static List<WatchlistRow> watchlist(WatchlistRow... rows) {
        return Arrays.asList(rows);
    }

    public static ValidationPolicy policy() {
        return ValidationPolicy.of(REF, 3);
    }
}
