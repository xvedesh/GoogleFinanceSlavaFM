package com.portfolio.dq.validate;

import com.portfolio.dq.model.MarketSnapshot;
import com.portfolio.dq.model.RawQuote;
import com.portfolio.dq.model.WatchlistRow;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

import static com.portfolio.dq.TestData.REF;
import static com.portfolio.dq.TestData.fd;
import static com.portfolio.dq.TestData.feedSnapshot;
import static com.portfolio.dq.TestData.policy;
import static com.portfolio.dq.TestData.ui;
import static com.portfolio.dq.TestData.uiSnapshot;
import static com.portfolio.dq.TestData.watchlist;
import static com.portfolio.dq.TestData.wl;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortfolioDataValidatorTest {

    private final PortfolioDataValidator validator = new PortfolioDataValidator();

    private static final List<WatchlistRow> TWO = watchlist(wl("WL-1", "SYN-ALFA", "USD"), wl("WL-2", "SYN-BRVO", "USD"));
    private static final RawQuote ALFA = ui("U1", "SYN-ALFA", "$100.00", "+1.00", "+1.01%", "up");
    private static final RawQuote BRVO = ui("U2", "SYN-BRVO", "$50.00", "-0.50", "-0.99%", "down");

    private ValidationReport run(List<WatchlistRow> w, MarketSnapshot ui, MarketSnapshot feed) {
        return validator.validate("unit", w, ui, feed, policy());
    }

    private static List<String> codes(ValidationReport r) {
        return r.findings().stream().map(f -> f.code() + "/" + f.severity()).collect(Collectors.toList());
    }

    private static Finding only(ValidationReport r, FindingCode code) {
        List<Finding> f = r.findings().stream().filter(x -> x.code() == code).collect(Collectors.toList());
        assertEquals(1, f.size(), () -> "exactly one " + code + " in " + r.summaryLine());
        return f.get(0);
    }

    @Test
    void cleanInputPassesWithNoFindings() {
        ValidationReport r = run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, BRVO), null);
        assertEquals(Verdict.PASS, r.verdict(), r.summaryLine());
        assertEquals(List.of(), r.findings());
        assertEquals(3L, r.uiAgeDays());
        assertEquals("[SYN-ALFA(U1, 1.01%)]", r.positiveMovers().toString());
        assertEquals(List.of("SYN-ALFA", "SYN-BRVO"), r.membership().present());
    }

    @Test
    void stalenessBoundaryIsInclusiveOfTheLimit() {
        assertEquals(Verdict.PASS, run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, BRVO), null).verdict());
        ValidationReport stale = run(TWO, uiSnapshot("en-US", "Dec 17, 2026", ALFA, BRVO), null);
        Finding f = only(stale, FindingCode.STALE_SNAPSHOT);
        assertEquals("4", f.facts().get("age_days"));
        assertEquals("3", f.facts().get("max_age_days"));
        assertEquals(List.of("UI-T-00", "POLICY"), f.evidenceRowIds());
        assertEquals(Verdict.FAIL, stale.verdict());
    }

    @Test
    void futureAsOfIsAnError() {
        Finding f = only(run(TWO, uiSnapshot("en-US", "Dec 22, 2026", ALFA, BRVO), null), FindingCode.FUTURE_AS_OF);
        assertEquals("-1", f.facts().get("age_days"));
    }

    @Test
    void missingAndUnparseableAsOf() {
        ValidationReport none = run(TWO, uiSnapshot("en-US", null, ALFA, BRVO), null);
        assertEquals("UI-T-00", only(none, FindingCode.MISSING_AS_OF).evidenceRowIds().get(0));
        assertNull(none.uiAgeDays());
        assertTrue(none.hasMissingPriceOrDate());

        ValidationReport bad = run(TWO, uiSnapshot("en-US", "18.12.2026", ALFA, BRVO), null);
        assertEquals("as_of", only(bad, FindingCode.UNPARSEABLE_VALUE).field());
        assertTrue(bad.hasMissingPriceOrDate());
    }

    @Test
    void membershipErrorWhenRequiredWarnWhenNot() {
        MarketSnapshot onlyAlfa = uiSnapshot("en-US", "Dec 18, 2026", ALFA);
        Finding f = only(run(TWO, onlyAlfa, null), FindingCode.MISSING_EXPECTED_TICKER);
        assertEquals(Severity.ERROR, f.severity());
        assertEquals("SYN-BRVO", f.symbol());
        assertEquals(List.of("WL-2"), f.evidenceRowIds());

        ValidationPolicy reportOnly = new ValidationPolicy("POLICY", REF, 3, new BigDecimal("0.01"), new BigDecimal("0.05"), false);
        ValidationReport r = validator.validate("unit", TWO, onlyAlfa, null, reportOnly);
        assertEquals(Severity.WARN, only(r, FindingCode.MISSING_EXPECTED_TICKER).severity());
        assertEquals(Verdict.PASS, r.verdict());
    }

    @Test
    void unexpectedTickerIsInformationalOnly() {
        RawQuote extra = ui("U3", "SYN-ZZZZ", "$5.00", "0.00", "0.00%", "flat");
        ValidationReport r = run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, BRVO, extra), null);
        assertEquals(Severity.INFO, only(r, FindingCode.UNEXPECTED_TICKER).severity());
        assertEquals(Verdict.PASS, r.verdict());
    }

    @Test
    void duplicatesAreReportedInWatchlistAndSnapshot() {
        List<WatchlistRow> dup = watchlist(wl("WL-1", "SYN-ALFA", "USD"), wl("WL-2", " syn-alfa ", "USD"));
        Finding w = only(run(dup, uiSnapshot("en-US", "Dec 18, 2026", ALFA), null), FindingCode.DUPLICATE_TICKER);
        assertEquals("WATCHLIST", w.scope());
        assertEquals(List.of("WL-1", "WL-2"), w.evidenceRowIds());

        RawQuote alfaAgain = ui("U9", "SYN-ALFA", "$100.00", "+1.00", "+1.01%", "up");
        Finding u = only(run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, BRVO, alfaAgain), null), FindingCode.DUPLICATE_TICKER);
        assertEquals("UI", u.scope());
        assertEquals(List.of("U1", "U9"), u.evidenceRowIds());
    }

    @Test
    void missingSymbolInWatchlistAndSnapshot() {
        List<WatchlistRow> blank = watchlist(wl("WL-1", "SYN-ALFA", "USD"), wl("WL-2", null, null));
        assertEquals("WATCHLIST", only(run(blank, uiSnapshot("en-US", "Dec 18, 2026", ALFA), null), FindingCode.MISSING_SYMBOL).scope());
        RawQuote noSymbol = ui("U3", " ", "$5.00", "0.00", "0.00%", "flat");
        assertEquals("UI", only(run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, BRVO, noSymbol), null),
                FindingCode.MISSING_SYMBOL).scope());
    }

    @Test
    void priceProblemsAreDistinguished() {
        RawQuote missing = ui("U2", "SYN-BRVO", "\u2014", "-0.50", "-0.99%", "down");
        assertEquals("U2", only(run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, missing), null), FindingCode.MISSING_PRICE)
                .evidenceRowIds().get(0));

        RawQuote garbled = ui("U2", "SYN-BRVO", "$5,00.00", "-0.50", "-0.99%", "down");
        Finding g = only(run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, garbled), null), FindingCode.UNPARSEABLE_VALUE);
        assertEquals("price", g.field());
        assertEquals("$5,00.00", g.actual());

        RawQuote zero = ui("U2", "SYN-BRVO", "$0.00", "0.00", "0.00%", "flat");
        only(run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, zero), null), FindingCode.NON_POSITIVE_PRICE);

        RawQuote noCurrency = ui("U2", "SYN-BRVO", "50.00", "-0.50", "-0.99%", "down");
        assertEquals("none shown", only(run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, noCurrency), null),
                FindingCode.UNKNOWN_CURRENCY).actual());
    }

    @Test
    void missingAndUnparseableChange() {
        RawQuote bothMissing = ui("U2", "SYN-BRVO", "$50.00", "\u2014", "\u2014", null);
        assertEquals("change", only(run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, bothMissing), null),
                FindingCode.MISSING_CHANGE).field());

        RawQuote pctMissing = ui("U2", "SYN-BRVO", "$50.00", "-0.50", "", null);
        assertEquals("change_percent", only(run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, pctMissing), null),
                FindingCode.MISSING_CHANGE).field());

        RawQuote pctNoSign = ui("U2", "SYN-BRVO", "$50.00", "-0.50", "-0.99", "down");
        assertEquals("change_percent", only(run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, pctNoSign), null),
                FindingCode.UNPARSEABLE_VALUE).field());

        RawQuote badCue = ui("U2", "SYN-BRVO", "$50.00", "-0.50", "-0.99%", "sideways");
        assertEquals("direction", only(run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, badCue), null),
                FindingCode.UNPARSEABLE_VALUE).field());
    }

    @Test
    void signErrorsInsideOneRow() {
        RawQuote changeVsPct = ui("U2", "SYN-BRVO", "$50.00", "+0.50", "-0.99%", "down");
        Finding a = only(run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, changeVsPct), null), FindingCode.SIGN_MISMATCH);
        assertEquals("change_percent", a.field());
        assertEquals("-0.99", a.actual());

        RawQuote cueVsValue = ui("U2", "SYN-BRVO", "$50.00", "+0.50", "+1.01%", "down");
        Finding b = only(run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, cueVsValue), null), FindingCode.SIGN_MISMATCH);
        assertEquals("direction", b.field());
        assertEquals("up", b.expected());
        assertEquals("down", b.actual());

        RawQuote accounting = ui("U2", "SYN-BRVO", "$50.00", "(0.50)", "-0.99%", "down");
        assertEquals(Verdict.PASS, run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, accounting), null).verdict(),
                "accounting negative (0.50) is -0.50, consistent with -0.99%");
    }

    @Test
    void changePercentMustMatchChangeOverPreviousClose() {
        RawQuote scaled = ui("U2", "SYN-BRVO", "$50.00", "-0.50", "-9.90%", "down");
        Finding f = only(run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, scaled), null), FindingCode.INCONSISTENT_CHANGE);
        assertEquals("-0.99", f.expected());
        assertEquals("-9.90", f.actual());
        RawQuote withinTolerance = ui("U2", "SYN-BRVO", "$50.00", "-0.50", "-1.04%", "down");
        assertEquals(Verdict.PASS, run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, withinTolerance), null).verdict());
    }

    @Test
    void currencyMismatchAgainstWatchlist() {
        RawQuote eur = ui("U2", "SYN-BRVO", "\u20AC50.00", "-0.50", "-0.99%", "down");
        Finding f = only(run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, eur), null), FindingCode.CURRENCY_MISMATCH);
        assertEquals("UI_VS_WATCHLIST", f.scope());
        assertEquals("USD", f.expected());
        assertEquals("EUR", f.actual());
        assertEquals(List.of("U2", "WL-2"), f.evidenceRowIds());
    }

    @Test
    void reconciliationAgainstTheFeed() {
        MarketSnapshot uiSnap = uiSnapshot("en-US", "Dec 18, 2026", ALFA, BRVO);
        MarketSnapshot agree = feedSnapshot("2026-12-18",
                fd("F1", "SYN-ALFA", "100.00", "USD", "1.00", "1.01"), fd("F2", "SYN-BRVO", "50.00", "USD", "-0.50", "-0.99"));
        assertEquals(List.of(), run(TWO, uiSnap, agree).findings());

        MarketSnapshot atTolerance = feedSnapshot("2026-12-18",
                fd("F1", "SYN-ALFA", "100.01", "USD", "1.01", "1.02"), fd("F2", "SYN-BRVO", "50.00", "USD", "-0.50", "-0.99"));
        assertEquals(Verdict.PASS, run(TWO, uiSnap, atTolerance).verdict(), "|diff| == tolerance is accepted");

        MarketSnapshot drift = feedSnapshot("2026-12-17",
                fd("F1", "SYN-ALFA", "100.02", "USD", "1.02", "1.03"), fd("F2", "SYN-BRVO", "50.00", "EUR", "0.50", "1.01"));
        ValidationReport r = run(TWO, uiSnap, drift);
        // CHANGE_MISMATCH added after review (R-08): SYN-ALFA change +1.00 vs feed +1.02 exceeds the 0.01 tolerance
        assertEquals(List.of("AS_OF_MISMATCH/ERROR", "PRICE_MISMATCH/ERROR", "CHANGE_MISMATCH/ERROR", "CURRENCY_MISMATCH/ERROR",
                "SIGN_MISMATCH/ERROR"), codes(r));
        assertEquals("0.02", only(r, FindingCode.PRICE_MISMATCH).facts().get("abs_difference"));
        assertEquals("UI_VS_FEED", only(r, FindingCode.CURRENCY_MISMATCH).scope());
        assertEquals(List.of("U2", "F2"), only(r, FindingCode.SIGN_MISMATCH).evidenceRowIds());

        MarketSnapshot partial = feedSnapshot("2026-12-18", fd("F1", "SYN-ALFA", "100.00", "USD", "1.00", "1.01"));
        ValidationReport p = run(TWO, uiSnap, partial);
        assertEquals(Severity.WARN, only(p, FindingCode.MISSING_IN_FEED).severity());
        assertEquals(Verdict.PASS, p.verdict());
    }

    @Test
    void feedIntegrityIsCheckedToo() {
        MarketSnapshot badFeed = feedSnapshot("2026-12-18",
                fd("F1", "SYN-ALFA", "100.00", "USD", "1.00", "-1.01"), fd("F2", "SYN-BRVO", "50.00", "USD", "-0.50", "-0.99"));
        ValidationReport r = run(TWO, uiSnapshot("en-US", "Dec 18, 2026", ALFA, BRVO), badFeed);
        List<Finding> feedFindings = r.findings().stream().filter(f -> f.scope().equals("FEED")).collect(Collectors.toList());
        assertEquals(1, feedFindings.size(), r::summaryLine);
        assertEquals(FindingCode.SIGN_MISMATCH, feedFindings.get(0).code());
    }

    @Test
    void findingIdsAreSequentialAndDeterministic() {
        MarketSnapshot messy = uiSnapshot("en-US", "Dec 1, 2026",
                ui("U1", "SYN-ALFA", "\u20AC100.00", "+1.00", "-1.01%", "up"), ui("U2", "SYN-BRVO", "\u2014", "\u2014", "\u2014", null));
        ValidationReport a = run(TWO, messy, null);
        ValidationReport b = run(TWO, messy, null);
        assertEquals(a.summaryLine(), b.summaryLine());
        for (int i = 0; i < a.findings().size(); i++) {
            assertEquals(String.format("F-%02d", i + 1), a.findings().get(i).findingId());
        }
        // U1 has two distinct sign errors: change (+) vs change % (-), and cue "up" vs change % (-)
        assertEquals(List.of("CURRENCY_MISMATCH", "MISSING_CHANGE", "MISSING_PRICE", "SIGN_MISMATCH", "SIGN_MISMATCH",
                "STALE_SNAPSHOT"), a.errorCodes());
        assertThrows(UnsupportedOperationException.class, () -> a.findings().clear(), "report is immutable");
    }

    @Test
    void policyRejectsNonsense() {
        assertThrows(IllegalArgumentException.class, () -> new ValidationPolicy("P", REF, -1, BigDecimal.ONE, BigDecimal.ONE, true));
        assertThrows(IllegalArgumentException.class,
                () -> new ValidationPolicy("P", REF, 1, new BigDecimal("-0.01"), BigDecimal.ONE, true));
        assertEquals("2026-12-21", policy().fields().get("reference_date"));
    }
}
