package com.portfolio.dq.validate;

import com.portfolio.dq.model.MarketSnapshot;
import com.portfolio.dq.model.ParsedValue;
import com.portfolio.dq.model.SourceKind;
import com.portfolio.dq.model.SourceRef;
import com.portfolio.dq.parse.AsOfDateParser;
import com.portfolio.dq.parse.LocaleNumberParser;
import com.portfolio.dq.parse.NumberFormatSpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import static com.portfolio.dq.TestData.fd;
import static com.portfolio.dq.TestData.feedSnapshot;
import static com.portfolio.dq.TestData.policy;
import static com.portfolio.dq.TestData.ui;
import static com.portfolio.dq.TestData.uiSnapshot;
import static com.portfolio.dq.TestData.watchlist;
import static com.portfolio.dq.TestData.wl;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * ADDED AFTER REVIEW (2026-12-21). Regression cases from an independent review of the data gate. Each test names
 * the review item it pins (R-07 .. R-10); the probe inputs are reproduced as written by the reviewer.
 */
class PostReviewDataGateTest {

    private final PortfolioDataValidator validator = new PortfolioDataValidator();

    private ValidationReport run(MarketSnapshot ui, MarketSnapshot feed) {
        return validator.validate("review", watchlist(wl("WL-01", "SYN-A", "USD")), ui, feed, policy());
    }

    private static List<String> codes(ValidationReport r) {
        return r.findings().stream().map(f -> f.code() + "/" + f.severity()).collect(Collectors.toList());
    }

    // R-07: a value that rounds to zero at displayed precision is compatible with either sign or cue

    @Test
    void r07TinyMoveThatRoundsToZeroPercentIsNotASignMismatch() {
        ValidationReport r = run(uiSnapshot("en-US", "Dec 18, 2026", ui("U1", "SYN-A", "$1,198.40", "+0.01", "0.00%", "up")), null);
        assertEquals(List.of(), codes(r), r::summaryLine);
    }

    @Test
    void r07ZeroPercentOnThePageAgainstATinyFeedMoveIsNotASignMismatch() {
        ValidationReport r = run(uiSnapshot("en-US", "Dec 18, 2026", ui("U1", "SYN-A", "$1,198.40", "+0.05", "0.00%", null)),
                feedSnapshot("2026-12-18", fd("F1", "SYN-A", "1198.40", "USD", "0.05", "0.004")));
        assertEquals(List.of(), codes(r), r::summaryLine);
    }

    @Test
    void r07NonZeroValuesWithOppositeSignsAreStillMismatches() {
        ValidationReport r = run(uiSnapshot("en-US", "Dec 18, 2026", ui("U1", "SYN-A", "$1,198.40", "+0.01", "-0.01%", "up")), null);
        assertEquals(List.of("SIGN_MISMATCH/ERROR", "SIGN_MISMATCH/ERROR"), codes(r), r::summaryLine);
    }

    // R-08: the size of the move is reconciled, not only its sign

    @Test
    void r08SameSignButDifferentSizeIsAChangeMismatch() {
        ValidationReport r = run(uiSnapshot("en-US", "Dec 18, 2026", ui("U1", "SYN-A", "$322.40", "+6.95", "+2.20%", "up")),
                feedSnapshot("2026-12-18", fd("F1", "SYN-A", "322.40", "USD", "2.18", "0.68")));
        assertEquals(List.of("CHANGE_MISMATCH/ERROR", "CHANGE_MISMATCH/ERROR"), codes(r), r::summaryLine);
        assertEquals("SYN-A change % +2.20 (U1) vs feed +0.68 (F1), |diff| 1.52 > 0.05", r.findings().get(0).message());
        assertEquals("SYN-A change +6.95 (U1) vs feed +2.18 (F1), |diff| 4.77 > 0.01", r.findings().get(1).message());
    }

    @Test
    void r08DifferencesWithinToleranceAndOppositeSignsAreReportedOnce() {
        ValidationReport within = run(uiSnapshot("en-US", "Dec 18, 2026", ui("U1", "SYN-A", "$322.40", "+6.95", "+2.20%", "up")),
                feedSnapshot("2026-12-18", fd("F1", "SYN-A", "322.40", "USD", "6.95", "2.203")));
        assertEquals(List.of(), codes(within), within::summaryLine);
        ValidationReport opposite = run(uiSnapshot("en-US", "Dec 18, 2026", ui("U1", "SYN-A", "$322.40", "+6.95", "+2.20%", "up")),
                feedSnapshot("2026-12-18", fd("F1", "SYN-A", "322.40", "USD", "-6.95", "-2.11")));
        assertEquals(List.of("SIGN_MISMATCH/ERROR"), codes(opposite), "one finding for the row pair, not three");
    }

    @Test
    void r08ImpliedPreviousCloseMustBePositive() {
        ValidationReport r = run(uiSnapshot("en-US", "Dec 18, 2026", ui("U1", "SYN-A", "$1.00", "+5.00", "+1.00%", "up")), null);
        assertEquals(List.of("INCONSISTENT_CHANGE/ERROR"), codes(r), r::summaryLine);
    }

    // R-09: English month names come from an explicit table, so the result does not depend on the JDK version

    @ParameterizedTest
    @CsvSource({
            "en-GB, 4 Sep 2026, 2026-09-04", "en-GB, 4 Sept 2026, 2026-09-04", "en-GB, 4 Sept. 2026, 2026-09-04",
            "en-GB, 4 September 2026, 2026-09-04", "en-US, 'Sep 4, 2026', 2026-09-04", "en-US, 'Sept 4, 2026', 2026-09-04",
            "en-US, 'Dec 4, 2026', 2026-12-04", "en-US, 'December 4, 2026', 2026-12-04", "en-GB, 04/09/2026, 2026-09-04",
            "en-US, 09/04/2026, 2026-09-04"})
    void r09MonthNamesParseOnEveryJdk(String locale, String raw, String iso) {
        ParsedValue<LocalDate> v = AsOfDateParser.parse(raw, NumberFormatSpec.forTag(locale));
        assertEquals(ParsedValue.Status.OK, v.status(), () -> raw + ": " + v.reason());
        assertEquals(LocalDate.parse(iso), v.value());
    }

    @ParameterizedTest
    @CsvSource({"en-US, Dec 18", "en-US, 'Smarch 4, 2026'", "en-GB, 31 Sep 2026", "en-US, 'Feb 30, 2026'", "en-GB, 'Sep 4, 2026'"})
    void r09IncompleteOrImpossibleDatesStayInvalid(String locale, String raw) {
        assertEquals(ParsedValue.Status.INVALID, AsOfDateParser.parse(raw, NumberFormatSpec.forTag(locale)).status(), raw);
    }

    // R-01 (data side): dash variants are read as a minus sign, the same set the explanation verifier uses

    @ParameterizedTest
    @ValueSource(strings = {"-0.40", "\u22120.40", "\u20130.40", "\u20140.40", "\u20100.40", "\u20110.40", "\u20120.40",
            "\u20150.40", "\uFE630.40", "\uFF0D0.40", "(0.40)"})
    void r01DashVariantsAreMinus(String raw) {
        assertEquals(new BigDecimal("-0.40"), LocaleNumberParser.parseDecimal(raw, NumberFormatSpec.forTag("en-US")).value(), raw);
    }

    // R-10: missing inputs are findings, never a silent skip or an empty PASS

    @Test
    void r10BlankWatchlistCurrencyIsFlagged() {
        ValidationReport r = validator.validate("review", watchlist(wl("WL-01", "SYN-A", null)),
                uiSnapshot("en-US", "Dec 18, 2026", ui("U1", "SYN-A", "\u20AC12.60", "-0.05", "-0.40%", "down")), null, policy());
        assertEquals(List.of("MISSING_EXPECTED_CURRENCY/ERROR"), codes(r), r::summaryLine);
    }

    @Test
    void r10LowerCaseWatchlistCurrencyIsRejectedNotCompared() {
        ValidationReport r = validator.validate("review", watchlist(wl("WL-01", "SYN-A", "usd")),
                uiSnapshot("en-US", "Dec 18, 2026", ui("U1", "SYN-A", "$12.60", "-0.05", "-0.40%", "down")), null, policy());
        assertEquals(List.of("UNKNOWN_CURRENCY/ERROR"), codes(r), r::summaryLine);
    }

    @Test
    void r10EmptyWatchlistAndEmptySnapshotFail() {
        ValidationReport r = validator.validate("review", List.of(), uiSnapshot("en-US", "Dec 18, 2026"), null, policy());
        assertEquals(Verdict.FAIL, r.verdict());
        assertEquals(List.of("EMPTY_INPUT/ERROR", "EMPTY_INPUT/ERROR"), codes(r), r::summaryLine);
    }

    @Test
    void r10AnAssumedLocaleIsReportedNotHidden() {
        MarketSnapshot assumed = new MarketSnapshot("UI-T", SourceKind.UI_HTML_CAPTURE, "UI-T-00", "en-US", "Dec 18, 2026",
                List.of(ui("U1", "SYN-A", "$12.60", "-0.05", "-0.40%", "down")), new SourceRef("test", "$"),
                List.of(MarketSnapshot.ASSUMED_LOCALE));
        ValidationReport r = run(assumed, null);
        assertEquals(List.of("ASSUMED_LOCALE/ERROR"), codes(r), r::summaryLine);
        assertEquals(List.of("UI-T-00"), r.findings().get(0).evidenceRowIds());
    }
}
