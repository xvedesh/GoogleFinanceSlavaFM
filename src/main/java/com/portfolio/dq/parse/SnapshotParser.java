package com.portfolio.dq.parse;

import com.portfolio.dq.model.Direction;
import com.portfolio.dq.model.MarketSnapshot;
import com.portfolio.dq.model.ParsedQuote;
import com.portfolio.dq.model.ParsedSnapshot;
import com.portfolio.dq.model.ParsedValue;
import com.portfolio.dq.model.RawQuote;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Turns a raw snapshot into typed values using only the snapshot's declared locale. */
public final class SnapshotParser {

    private SnapshotParser() {
    }

    public static ParsedSnapshot parse(MarketSnapshot snapshot) {
        NumberFormatSpec spec = NumberFormatSpec.forTag(snapshot.locale());
        ParsedValue<LocalDate> asOf = AsOfDateParser.parse(snapshot.asOf(), spec);
        List<ParsedQuote> quotes = new ArrayList<>();
        for (RawQuote q : snapshot.rows()) {
            quotes.add(parseQuote(q, spec));
        }
        return new ParsedSnapshot(snapshot, asOf, quotes);
    }

    static ParsedQuote parseQuote(RawQuote q, NumberFormatSpec spec) {
        MoneyParser.Money money = MoneyParser.parse(q.price(), spec);
        ParsedValue<String> currency = resolveCurrency(q.currency(), money.currency());
        ParsedValue<BigDecimal> change = LocaleNumberParser.parseDecimal(q.change(), spec);
        ParsedValue<BigDecimal> pct = LocaleNumberParser.parsePercent(q.changePercent(), spec);
        ParsedValue<Direction> cue;
        try {
            Direction d = Direction.ofCue(q.direction());
            cue = d == null ? ParsedValue.missing(q.direction()) : ParsedValue.ok(d, q.direction());
        } catch (IllegalArgumentException e) {
            cue = ParsedValue.invalid(q.direction(), e.getMessage());
        }
        return new ParsedQuote(q, money.amount(), currency, change, pct, cue);
    }

    /** An explicit currency field wins; if the displayed symbol disagrees with it the value is INVALID. */
    static ParsedValue<String> resolveCurrency(String explicit, ParsedValue<String> shown) {
        if (explicit == null || explicit.isBlank()) {
            return shown;
        }
        String code = explicit.strip();
        if (!code.matches("[A-Z]{3}")) {
            return ParsedValue.invalid(explicit, "currency field is not an ISO-4217 code");
        }
        if (shown.isOk() && !shown.value().equals(code)) {
            return ParsedValue.invalid(explicit, "price shows " + shown.value() + " but currency field says " + code);
        }
        return ParsedValue.ok(code, explicit);
    }
}
