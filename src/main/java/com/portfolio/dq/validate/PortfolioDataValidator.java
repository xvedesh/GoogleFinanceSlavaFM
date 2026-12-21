package com.portfolio.dq.validate;

import com.portfolio.dq.model.Direction;
import com.portfolio.dq.model.MarketSnapshot;
import com.portfolio.dq.model.ParsedQuote;
import com.portfolio.dq.model.ParsedSnapshot;
import com.portfolio.dq.model.ParsedValue;
import com.portfolio.dq.model.WatchlistRow;
import com.portfolio.dq.parse.SnapshotParser;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Pure, browser-free data-quality validation of an expected watchlist against a UI capture and an optional
 * reference feed. Checks run in a fixed order so finding ids (F-01, F-02, ...) are stable for a given input:
 * watchlist integrity, UI snapshot integrity, feed integrity, freshness, membership, currency vs watchlist,
 * UI-vs-feed reconciliation.
 *
 * <p>Sign rules treat a value that is zero at its displayed precision ("0.00%") as compatible with either sign or
 * direction cue: a +0.01 move on a $1,198.40 price rounds to 0.00% and is not a contradiction.
 */
public final class PortfolioDataValidator {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    public ValidationReport validate(String caseId, List<WatchlistRow> watchlist, MarketSnapshot uiSnapshot,
                                     MarketSnapshot feedSnapshot, ValidationPolicy policy) {
        Objects.requireNonNull(caseId, "caseId");
        Objects.requireNonNull(watchlist, "watchlist");
        Objects.requireNonNull(uiSnapshot, "uiSnapshot");
        Objects.requireNonNull(policy, "policy");
        ParsedSnapshot ui = SnapshotParser.parse(uiSnapshot);
        ParsedSnapshot feed = feedSnapshot == null ? null : SnapshotParser.parse(feedSnapshot);
        Collector out = new Collector();

        checkWatchlist(watchlist, out);
        checkSnapshot(ui, "UI", policy, out);
        if (feed != null) {
            checkSnapshot(feed, "FEED", policy, out);
        }
        Long ageDays = checkFreshness(ui, policy, out);
        TickerMembership membership = checkMembership(watchlist, ui, policy, out);
        checkCurrencyAgainstWatchlist(watchlist, ui, out);
        if (feed != null) {
            reconcile(ui, feed, policy, out);
        }
        return new ValidationReport(caseId, out.findings, membership, positiveMovers(watchlist, ui), ageDays,
                policy, watchlist, ui, feed);
    }

    // ---------------------------------------------------------------- watchlist

    private void checkWatchlist(List<WatchlistRow> watchlist, Collector out) {
        if (watchlist.isEmpty()) {
            out.add(FindingCode.EMPTY_INPUT, Severity.ERROR, "WATCHLIST", null, "rows", "at least 1 row", "0 rows",
                    List.of(), Map.of(), "the watchlist has no rows, so nothing can be checked");
        }
        Map<String, List<String>> bySymbol = new LinkedHashMap<>();
        for (WatchlistRow row : watchlist) {
            String s = TickerMembership.normalize(row.symbol());
            if (s == null) {
                out.add(FindingCode.MISSING_SYMBOL, Severity.ERROR, "WATCHLIST", null, "symbol", "a ticker symbol",
                        "blank", List.of(row.rowId()), Map.of(), "watchlist row " + row.rowId() + " has no symbol");
                continue;
            }
            bySymbol.computeIfAbsent(s, k -> new ArrayList<>()).add(row.rowId());
            if (row.expectedCurrency() == null) {
                out.add(FindingCode.MISSING_EXPECTED_CURRENCY, Severity.ERROR, "WATCHLIST", s, "currency",
                        "an ISO currency", "blank", List.of(row.rowId()), Map.of(),
                        s + " (" + row.rowId() + ") has no expected currency, so its quote currency cannot be checked");
            } else if (!isIsoCode(row.expectedCurrency())) {
                out.add(FindingCode.UNKNOWN_CURRENCY, Severity.ERROR, "WATCHLIST", s, "currency", "an ISO currency",
                        row.expectedCurrency(), List.of(row.rowId()), Map.of(),
                        s + " (" + row.rowId() + ") expected currency '" + row.expectedCurrency() + "' is not an upper-case ISO-4217 code");
            }
        }
        bySymbol.forEach((symbol, rowIds) -> {
            if (rowIds.size() > 1) {
                out.add(FindingCode.DUPLICATE_TICKER, Severity.ERROR, "WATCHLIST", symbol, "symbol", "1 row",
                        rowIds.size() + " rows", rowIds, kv("row_count", Integer.toString(rowIds.size())),
                        symbol + " appears " + rowIds.size() + " times in the watchlist " + rowIds);
            }
        });
    }

    // ---------------------------------------------------------------- snapshot integrity

    private void checkSnapshot(ParsedSnapshot snap, String scope, ValidationPolicy policy, Collector out) {
        String meta = snap.metaRowId();
        if (snap.quotes().isEmpty()) {
            out.add(FindingCode.EMPTY_INPUT, Severity.ERROR, scope, null, "rows", "at least 1 row", "0 rows",
                    List.of(meta), Map.of(), scope + " snapshot " + snap.snapshotId() + " has no rows");
        }
        if (snap.raw().assumptions().contains(MarketSnapshot.ASSUMED_LOCALE)) {
            out.add(FindingCode.ASSUMED_LOCALE, Severity.ERROR, scope, null, "locale", "a declared locale",
                    "assumed " + snap.raw().locale(), List.of(meta), Map.of(),
                    scope + " snapshot " + snap.snapshotId() + " declares no locale; numbers and dates were read as "
                            + snap.raw().locale() + ", which may misread them");
        }
        ParsedValue<LocalDate> asOf = snap.asOf();
        if (asOf.status() == ParsedValue.Status.MISSING) {
            out.add(FindingCode.MISSING_AS_OF, Severity.ERROR, scope, null, "as_of", "an as-of date", "none",
                    List.of(meta), Map.of(), scope + " snapshot " + snap.snapshotId() + " shows no as-of date");
        } else if (asOf.status() == ParsedValue.Status.INVALID) {
            out.add(FindingCode.UNPARSEABLE_VALUE, Severity.ERROR, scope, null, "as_of", "a date",
                    asOf.raw(), List.of(meta), Map.of(), scope + " as-of '" + asOf.raw() + "': " + asOf.reason());
        }
        Map<String, List<String>> bySymbol = new LinkedHashMap<>();
        for (ParsedQuote q : snap.quotes()) {
            String s = TickerMembership.normalize(q.symbol());
            if (s == null) {
                out.add(FindingCode.MISSING_SYMBOL, Severity.ERROR, scope, null, "symbol", "a ticker symbol", "blank",
                        List.of(q.rowId()), Map.of(), scope + " row " + q.rowId() + " has no symbol");
            } else {
                bySymbol.computeIfAbsent(s, k -> new ArrayList<>()).add(q.rowId());
            }
        }
        bySymbol.forEach((symbol, rowIds) -> {
            if (rowIds.size() > 1) {
                out.add(FindingCode.DUPLICATE_TICKER, Severity.ERROR, scope, symbol, "symbol", "1 row",
                        rowIds.size() + " rows", rowIds, kv("row_count", Integer.toString(rowIds.size())),
                        symbol + " appears " + rowIds.size() + " times in " + scope + " snapshot " + rowIds);
            }
        });
        for (ParsedQuote q : snap.quotes()) {
            checkQuote(q, scope, policy, out);
        }
    }

    private void checkQuote(ParsedQuote q, String scope, ValidationPolicy policy, Collector out) {
        String symbol = TickerMembership.normalize(q.symbol());
        List<String> ev = List.of(q.rowId());
        ParsedValue<BigDecimal> price = q.price();
        if (price.status() == ParsedValue.Status.MISSING) {
            out.add(FindingCode.MISSING_PRICE, Severity.ERROR, scope, symbol, "price", "a price", "none", ev, Map.of(),
                    symbol + " (" + q.rowId() + ") shows no price");
        } else if (price.status() == ParsedValue.Status.INVALID) {
            out.add(FindingCode.UNPARSEABLE_VALUE, Severity.ERROR, scope, symbol, "price", "a number", price.raw(), ev,
                    Map.of(), symbol + " price '" + price.raw() + "': " + price.reason());
        } else if (price.value().signum() <= 0) {
            out.add(FindingCode.NON_POSITIVE_PRICE, Severity.ERROR, scope, symbol, "price", "> 0",
                    price.value().toPlainString(), ev, Map.of(), symbol + " price is not positive: " + price.value().toPlainString());
        }
        if (price.isOk() && !q.currency().isOk()) {
            String actual = q.currency().status() == ParsedValue.Status.MISSING ? "none shown" : q.currency().reason();
            out.add(FindingCode.UNKNOWN_CURRENCY, Severity.ERROR, scope, symbol, "currency", "an ISO currency", actual,
                    ev, Map.of(), symbol + " currency cannot be determined: " + actual);
        }
        if (q.change().status() == ParsedValue.Status.MISSING && q.changePercent().status() == ParsedValue.Status.MISSING) {
            out.add(FindingCode.MISSING_CHANGE, Severity.ERROR, scope, symbol, "change", "a value", "none", ev, Map.of(),
                    symbol + " (" + q.rowId() + ") shows no change and no change %");
        } else {
            checkNumber(q.change(), "change", q, scope, out);
            checkNumber(q.changePercent(), "change_percent", q, scope, out);
        }
        if (q.directionCue().status() == ParsedValue.Status.INVALID) {
            out.add(FindingCode.UNPARSEABLE_VALUE, Severity.ERROR, scope, symbol, "direction", "up/down/flat",
                    q.directionCue().raw(), ev, Map.of(), symbol + " direction cue: " + q.directionCue().reason());
        }

        ParsedValue<BigDecimal> change = q.change();
        ParsedValue<BigDecimal> pct = q.changePercent();
        boolean signsConsistent = true;
        if (change.isOk() && pct.isOk() && !signsCompatible(change.value(), pct.value())) {
            signsConsistent = false;
            out.add(FindingCode.SIGN_MISMATCH, Severity.ERROR, scope, symbol, "change_percent",
                    "same sign as change " + signed(change.value()), signed(pct.value()), ev,
                    kv("change", change.value().toPlainString(), "change_percent", pct.value().toPlainString()),
                    symbol + " change " + signed(change.value()) + " and change % " + signed(pct.value()) + " have opposite signs");
        }
        ParsedValue<BigDecimal> moved = pct.isOk() ? pct : change;
        if (q.directionCue().isOk() && moved.isOk() && moved.value().signum() != 0
                && Direction.ofSign(moved.value()) != q.directionCue().value()) {
            signsConsistent = false;
            out.add(FindingCode.SIGN_MISMATCH, Severity.ERROR, scope, symbol, "direction",
                    Direction.ofSign(moved.value()).wire(), q.directionCue().value().wire(), ev,
                    kv("direction", q.directionCue().value().wire(), "change_percent", moved.value().toPlainString()),
                    symbol + " shows direction '" + q.directionCue().value().wire() + "' but the value is " + signed(moved.value()));
        }
        // A non-positive price is already NON_POSITIVE_PRICE; the previous-close check needs a positive price.
        if (signsConsistent && price.isOk() && price.value().signum() > 0 && change.isOk() && pct.isOk()) {
            BigDecimal previous = price.value().subtract(change.value());
            if (previous.signum() <= 0) {
                out.add(FindingCode.INCONSISTENT_CHANGE, Severity.ERROR, scope, symbol, "change",
                        "price - change > 0", previous.toPlainString(), ev,
                        kv("implied_previous_close", previous.toPlainString()),
                        symbol + " change " + signed(change.value()) + " implies a previous close of "
                                + previous.toPlainString() + " (price - change), which is not positive");
            } else {
                BigDecimal computed = change.value().multiply(HUNDRED)
                        .divide(previous, MathContext.DECIMAL64).setScale(2, RoundingMode.HALF_UP);
                if (computed.subtract(pct.value()).abs().compareTo(policy.percentTolerance()) > 0) {
                    out.add(FindingCode.INCONSISTENT_CHANGE, Severity.ERROR, scope, symbol, "change_percent",
                            computed.toPlainString(), pct.value().toPlainString(), ev,
                            kv("computed_change_percent", computed.toPlainString()),
                            symbol + " change % " + pct.value().toPlainString() + " does not match change/previous close = "
                                    + computed.toPlainString());
                }
            }
        }
    }

    private void checkNumber(ParsedValue<BigDecimal> v, String field, ParsedQuote q, String scope, Collector out) {
        String symbol = TickerMembership.normalize(q.symbol());
        if (v.status() == ParsedValue.Status.MISSING) {
            out.add(FindingCode.MISSING_CHANGE, Severity.ERROR, scope, symbol, field, "a value", "none",
                    List.of(q.rowId()), Map.of(), symbol + " (" + q.rowId() + ") shows no " + field);
        } else if (v.status() == ParsedValue.Status.INVALID) {
            out.add(FindingCode.UNPARSEABLE_VALUE, Severity.ERROR, scope, symbol, field, "a number", v.raw(),
                    List.of(q.rowId()), Map.of(), symbol + " " + field + " '" + v.raw() + "': " + v.reason());
        }
    }

    // ---------------------------------------------------------------- freshness

    private Long checkFreshness(ParsedSnapshot ui, ValidationPolicy policy, Collector out) {
        if (!ui.asOf().isOk()) {
            return null;
        }
        LocalDate asOf = ui.asOf().value();
        long age = ChronoUnit.DAYS.between(asOf, policy.referenceDate());
        Map<String, String> facts = new LinkedHashMap<>();
        facts.put("as_of", asOf.toString());
        facts.put("reference_date", policy.referenceDate().toString());
        facts.put("age_days", Long.toString(age));
        facts.put("max_age_days", Integer.toString(policy.maxAgeDays()));
        List<String> ev = List.of(ui.metaRowId(), policy.rowId());
        if (age < 0) {
            out.add(FindingCode.FUTURE_AS_OF, Severity.ERROR, "UI", null, "as_of", "<= " + policy.referenceDate(),
                    asOf.toString(), ev, facts, "UI snapshot is dated " + asOf + ", after the reference date " + policy.referenceDate());
        } else if (age > policy.maxAgeDays()) {
            out.add(FindingCode.STALE_SNAPSHOT, Severity.ERROR, "UI", null, "as_of",
                    "age <= " + policy.maxAgeDays() + " days", "age " + age + " days", ev, facts,
                    "UI snapshot as of " + asOf + " is " + age + " days old (max " + policy.maxAgeDays() + ") on " + policy.referenceDate());
        }
        return age;
    }

    // ---------------------------------------------------------------- membership & currency vs watchlist

    private TickerMembership checkMembership(List<WatchlistRow> watchlist, ParsedSnapshot ui, ValidationPolicy policy,
                                             Collector out) {
        List<String> expected = new ArrayList<>();
        for (WatchlistRow r : watchlist) {
            expected.add(r.symbol());
        }
        List<String> observed = new ArrayList<>();
        for (ParsedQuote q : ui.quotes()) {
            observed.add(q.symbol());
        }
        TickerMembership m = TickerMembership.compare(expected, observed);
        for (String symbol : m.missing()) {
            WatchlistRow row = firstWatchlistRow(watchlist, symbol);
            out.add(FindingCode.MISSING_EXPECTED_TICKER, policy.requireAllExpected() ? Severity.ERROR : Severity.WARN,
                    "UI_VS_WATCHLIST", symbol, "symbol", "present in UI snapshot", "absent",
                    List.of(row.rowId()), Map.of(), symbol + " (" + row.rowId() + ") is not in UI snapshot " + ui.snapshotId());
        }
        for (String symbol : m.unexpected()) {
            ParsedQuote q = firstQuote(ui, symbol);
            out.add(FindingCode.UNEXPECTED_TICKER, Severity.INFO, "UI_VS_WATCHLIST", symbol, "symbol",
                    "in watchlist", "not in watchlist", List.of(q.rowId()), Map.of(),
                    symbol + " (" + q.rowId() + ") is shown but not in the watchlist");
        }
        return m;
    }

    private void checkCurrencyAgainstWatchlist(List<WatchlistRow> watchlist, ParsedSnapshot ui, Collector out) {
        for (WatchlistRow row : watchlist) {
            String symbol = TickerMembership.normalize(row.symbol());
            if (symbol == null || row.expectedCurrency() == null || !isIsoCode(row.expectedCurrency())) {
                continue; // reported by checkWatchlist
            }
            ParsedQuote q = firstQuote(ui, symbol);
            if (q == null || !q.currency().isOk()) {
                continue;
            }
            if (!q.currency().value().equals(row.expectedCurrency())) {
                out.add(FindingCode.CURRENCY_MISMATCH, Severity.ERROR, "UI_VS_WATCHLIST", symbol, "currency",
                        row.expectedCurrency(), q.currency().value(), List.of(q.rowId(), row.rowId()),
                        kv("ui_currency", q.currency().value(), "watchlist_currency", row.expectedCurrency()),
                        symbol + " is quoted in " + q.currency().value() + " (" + q.rowId() + ") but the watchlist expects "
                                + row.expectedCurrency() + " (" + row.rowId() + ")");
            }
        }
    }

    // ---------------------------------------------------------------- UI vs feed reconciliation

    private void reconcile(ParsedSnapshot ui, ParsedSnapshot feed, ValidationPolicy policy, Collector out) {
        if (ui.asOf().isOk() && feed.asOf().isOk() && !ui.asOf().value().equals(feed.asOf().value())) {
            out.add(FindingCode.AS_OF_MISMATCH, Severity.ERROR, "UI_VS_FEED", null, "as_of",
                    feed.asOf().value().toString(), ui.asOf().value().toString(), List.of(ui.metaRowId(), feed.metaRowId()),
                    Map.of(), "UI as-of " + ui.asOf().value() + " differs from feed as-of " + feed.asOf().value());
        }
        List<String> seen = new ArrayList<>();
        for (ParsedQuote u : ui.quotes()) {
            String symbol = TickerMembership.normalize(u.symbol());
            if (symbol == null || seen.contains(symbol)) {
                continue;
            }
            seen.add(symbol);
            ParsedQuote f = firstQuote(feed, symbol);
            if (f == null) {
                out.add(FindingCode.MISSING_IN_FEED, Severity.WARN, "UI_VS_FEED", symbol, "symbol", "present in feed",
                        "absent", List.of(u.rowId()), Map.of(), symbol + " (" + u.rowId() + ") cannot be reconciled: not in feed");
                continue;
            }
            List<String> ev = List.of(u.rowId(), f.rowId());
            boolean sameCurrency = u.currency().isOk() && f.currency().isOk() && u.currency().value().equals(f.currency().value());
            if (u.currency().isOk() && f.currency().isOk() && !sameCurrency) {
                out.add(FindingCode.CURRENCY_MISMATCH, Severity.ERROR, "UI_VS_FEED", symbol, "currency",
                        f.currency().value(), u.currency().value(), ev,
                        kv("ui_currency", u.currency().value(), "feed_currency", f.currency().value()),
                        symbol + " currency " + u.currency().value() + " (" + u.rowId() + ") vs feed " + f.currency().value()
                                + " (" + f.rowId() + ")");
            }
            if (sameCurrency && u.price().isOk() && f.price().isOk()) {
                BigDecimal diff = u.price().value().subtract(f.price().value()).abs();
                if (diff.compareTo(policy.priceTolerance()) > 0) {
                    out.add(FindingCode.PRICE_MISMATCH, Severity.ERROR, "UI_VS_FEED", symbol, "price",
                            f.price().value().toPlainString(), u.price().value().toPlainString(), ev,
                            kv("abs_difference", diff.toPlainString()),
                            symbol + " price " + u.price().value().toPlainString() + " (" + u.rowId() + ") vs feed "
                                    + f.price().value().toPlainString() + " (" + f.rowId() + "), |diff| " + diff.toPlainString()
                                    + " > " + policy.priceTolerance().toPlainString());
                }
            }
            boolean pctSigns = true;
            if (u.changePercent().isOk() && f.changePercent().isOk()
                    && !signsCompatible(u.changePercent().value(), f.changePercent().value())) {
                pctSigns = false;
                out.add(FindingCode.SIGN_MISMATCH, Severity.ERROR, "UI_VS_FEED", symbol, "change_percent",
                        signed(f.changePercent().value()), signed(u.changePercent().value()), ev,
                        kv("ui_change_percent", u.changePercent().value().toPlainString(),
                                "feed_change_percent", f.changePercent().value().toPlainString()),
                        symbol + " change % " + signed(u.changePercent().value()) + " (" + u.rowId() + ") vs feed "
                                + signed(f.changePercent().value()) + " (" + f.rowId() + "): opposite signs");
            }
            // Size of the move, not only its sign. Skipped when the change % signs already disagree: that row pair
            // is reported once, as SIGN_MISMATCH.
            if (pctSigns && u.changePercent().isOk() && f.changePercent().isOk()) {
                BigDecimal diff = u.changePercent().value().subtract(f.changePercent().value()).abs();
                if (diff.compareTo(policy.percentTolerance()) > 0) {
                    out.add(FindingCode.CHANGE_MISMATCH, Severity.ERROR, "UI_VS_FEED", symbol, "change_percent",
                            signed(f.changePercent().value()), signed(u.changePercent().value()), ev,
                            kv("ui_change_percent", u.changePercent().value().toPlainString(),
                                    "feed_change_percent", f.changePercent().value().toPlainString(),
                                    "abs_difference", diff.toPlainString()),
                            symbol + " change % " + signed(u.changePercent().value()) + " (" + u.rowId() + ") vs feed "
                                    + signed(f.changePercent().value()) + " (" + f.rowId() + "), |diff| " + diff.toPlainString()
                                    + " > " + policy.percentTolerance().toPlainString());
                }
            }
            if (pctSigns && sameCurrency && u.change().isOk() && f.change().isOk()) {
                BigDecimal diff = u.change().value().subtract(f.change().value()).abs();
                if (diff.compareTo(policy.priceTolerance()) > 0) {
                    out.add(FindingCode.CHANGE_MISMATCH, Severity.ERROR, "UI_VS_FEED", symbol, "change",
                            signed(f.change().value()), signed(u.change().value()), ev,
                            kv("ui_change", u.change().value().toPlainString(),
                                    "feed_change", f.change().value().toPlainString(),
                                    "abs_difference", diff.toPlainString()),
                            symbol + " change " + signed(u.change().value()) + " (" + u.rowId() + ") vs feed "
                                    + signed(f.change().value()) + " (" + f.rowId() + "), |diff| " + diff.toPlainString()
                                    + " > " + policy.priceTolerance().toPlainString());
                }
            }
        }
    }

    // ---------------------------------------------------------------- derived facts

    private List<ValidationReport.PositiveMover> positiveMovers(List<WatchlistRow> watchlist, ParsedSnapshot ui) {
        List<String> expected = new ArrayList<>();
        for (WatchlistRow r : watchlist) {
            String s = TickerMembership.normalize(r.symbol());
            if (s != null) {
                expected.add(s);
            }
        }
        List<ValidationReport.PositiveMover> movers = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (ParsedQuote q : ui.quotes()) {
            String s = TickerMembership.normalize(q.symbol());
            if (s == null || seen.contains(s) || !expected.contains(s) || !q.changePercent().isOk()) {
                continue;
            }
            seen.add(s);
            if (q.changePercent().value().signum() > 0) {
                movers.add(new ValidationReport.PositiveMover(s, q.rowId(), q.changePercent().value()));
            }
        }
        return movers;
    }

    private static WatchlistRow firstWatchlistRow(List<WatchlistRow> watchlist, String symbol) {
        for (WatchlistRow r : watchlist) {
            if (symbol.equals(TickerMembership.normalize(r.symbol()))) {
                return r;
            }
        }
        throw new IllegalStateException("no watchlist row for " + symbol);
    }

    private static ParsedQuote firstQuote(ParsedSnapshot snap, String symbol) {
        for (ParsedQuote q : snap.quotes()) {
            if (symbol.equals(TickerMembership.normalize(q.symbol()))) {
                return q;
            }
        }
        return null;
    }

    /** Ordered key/value facts (Map.of iteration order is randomized per JVM, which would make output unstable). */
    static Map<String, String> kv(String... keyValues) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            m.put(keyValues[i], keyValues[i + 1]);
        }
        return m;
    }

    /** Same sign, or at least one value is zero at its displayed precision (zero is compatible with either sign). */
    static boolean signsCompatible(BigDecimal a, BigDecimal b) {
        return a.signum() == 0 || b.signum() == 0 || a.signum() == b.signum();
    }

    private static boolean isIsoCode(String c) {
        return c.matches("[A-Z]{3}");
    }

    static String signed(BigDecimal v) {
        return v.signum() > 0 ? "+" + v.toPlainString() : v.toPlainString();
    }

    /** Assigns stable sequential finding ids in emission order. */
    private static final class Collector {
        private final List<Finding> findings = new ArrayList<>();

        void add(FindingCode code, Severity severity, String scope, String symbol, String field, String expected,
                 String actual, List<String> evidence, Map<String, String> facts, String message) {
            String id = String.format("F-%02d", findings.size() + 1);
            findings.add(new Finding(id, code, severity, scope, symbol, field, expected, actual, evidence, facts, message));
        }
    }
}
