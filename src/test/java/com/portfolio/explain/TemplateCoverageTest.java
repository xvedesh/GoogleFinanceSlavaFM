package com.portfolio.explain;

import com.portfolio.dq.model.MarketSnapshot;
import com.portfolio.dq.model.SourceKind;
import com.portfolio.dq.model.SourceRef;
import com.portfolio.dq.model.WatchlistRow;
import com.portfolio.dq.validate.Finding;
import com.portfolio.dq.validate.FindingCode;
import com.portfolio.dq.validate.PortfolioDataValidator;
import com.portfolio.dq.validate.ValidationReport;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static com.portfolio.dq.TestData.fd;
import static com.portfolio.dq.TestData.feedSnapshot;
import static com.portfolio.dq.TestData.policy;
import static com.portfolio.dq.TestData.ui;
import static com.portfolio.dq.TestData.uiSnapshot;
import static com.portfolio.dq.TestData.watchlist;
import static com.portfolio.dq.TestData.wl;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ADDED AFTER REVIEW. The v2 verifier is stricter, so the deterministic template must still produce an accepted
 * explanation for every kind of ERROR finding, not only for the five fixture cases.
 */
class TemplateCoverageTest {

    private static final List<WatchlistRow> A = watchlist(wl("WL-01", "SYN-A", "USD"));
    private static final List<WatchlistRow> AB = watchlist(wl("WL-01", "SYN-A", "USD"), wl("WL-02", "SYN-B", "USD"));

    private static Map<String, ValidationReport> reports() {
        PortfolioDataValidator v = new PortfolioDataValidator();
        Map<String, ValidationReport> m = new LinkedHashMap<>();
        m.put("change size differs from the feed", v.validate("t1", A,
                uiSnapshot("en-US", "Dec 18, 2026", ui("U1", "SYN-A", "$322.40", "+6.95", "+2.20%", "up")),
                feedSnapshot("2026-12-18", fd("F1", "SYN-A", "322.40", "USD", "2.18", "0.68")), policy()));
        m.put("feed drift: date, price, change, currency, sign", v.validate("t2", AB,
                uiSnapshot("en-US", "Dec 18, 2026", ui("U1", "SYN-A", "$100.00", "+1.00", "+1.01%", "up"),
                        ui("U2", "SYN-B", "$50.00", "-0.50", "-0.99%", "down")),
                feedSnapshot("2026-12-17", fd("F1", "SYN-A", "100.02", "USD", "1.02", "1.03"),
                        fd("F2", "SYN-B", "50.00", "EUR", "0.50", "1.01")), policy()));
        m.put("change % inconsistent with change and price", v.validate("t3", A,
                uiSnapshot("en-US", "Dec 18, 2026", ui("U1", "SYN-A", "$322.40", "+6.95", "+5.00%", "up")), null, policy()));
        m.put("previous close not positive", v.validate("t4", A,
                uiSnapshot("en-US", "Dec 18, 2026", ui("U1", "SYN-A", "$1.00", "+5.00", "+1.00%", "up")), null, policy()));
        m.put("price not positive", v.validate("t5", A,
                uiSnapshot("en-US", "Dec 18, 2026", ui("U1", "SYN-A", "-$12.60", "-0.05", "-0.40%", "down")), null, policy()));
        m.put("duplicate row and missing ticker", v.validate("t6", AB,
                uiSnapshot("en-US", "Dec 18, 2026", ui("U1", "SYN-A", "$10.00", "+0.10", "+1.01%", "up"),
                        ui("U2", "SYN-A", "$10.00", "+0.10", "+1.01%", "up")), null, policy()));
        m.put("snapshot dated after the reference date", v.validate("t7", A,
                uiSnapshot("en-US", "Dec 25, 2026", ui("U1", "SYN-A", "$10.00", "+0.10", "+1.01%", "up")), null, policy()));
        m.put("row change vs change % and direction cue", v.validate("t8", AB,
                uiSnapshot("en-US", "Dec 18, 2026", ui("U1", "SYN-A", "$100.00", "+0.65", "-0.65%", "down"),
                        ui("U2", "SYN-B", "$100.00", "+0.78", "+0.78%", "down")), null, policy()));
        m.put("empty inputs", v.validate("t9", List.of(), uiSnapshot("en-US", "Dec 18, 2026"), null, policy()));
        m.put("watchlist currency blank or not ISO", v.validate("t10",
                watchlist(wl("WL-01", "SYN-A", null), wl("WL-02", "SYN-B", "usd")),
                uiSnapshot("en-US", "Dec 18, 2026", ui("U1", "SYN-A", "$10.00", "+0.10", "+1.01%", "up"),
                        ui("U2", "SYN-B", "$10.00", "+0.10", "+1.01%", "up")), null, policy()));
        m.put("locale assumed by the reader", v.validate("t11", A,
                new MarketSnapshot("UI-T", SourceKind.UI_HTML_CAPTURE, "UI-T-00", "en-US", "Dec 18, 2026",
                        List.of(ui("U1", "SYN-A", "$10.00", "+0.10", "+1.01%", "up")), new SourceRef("test", "$"),
                        List.of(MarketSnapshot.ASSUMED_LOCALE)), null, policy()));
        return m;
    }

    @TestFactory
    Stream<DynamicTest> templateIsAcceptedForEverySyntheticReport() {
        List<DynamicTest> tests = new ArrayList<>();
        for (Map.Entry<String, ValidationReport> e : reports().entrySet()) {
            tests.add(DynamicTest.dynamicTest(e.getKey(), () -> {
                ValidationReport r = e.getValue();
                Explanation x = new TemplateExplainer().explain(r);
                VerificationResult result = new ExplanationVerifier().verify(r, x);
                assertEquals(VerificationResult.Decision.ACCEPTED, result.decision(), () -> result.summaryLine() + "\n"
                        + ExplanationJson.toJson(x));
            }));
        }
        return tests.stream();
    }

    @Test
    void theSyntheticReportsCoverEveryErrorCodeThatIsExplainedInsteadOfWithheld() {
        Set<FindingCode> seen = EnumSet.noneOf(FindingCode.class);
        for (ValidationReport r : reports().values()) {
            for (Finding f : r.errors()) {
                seen.add(f.code());
            }
        }
        for (FindingCode code : new FindingCode[]{FindingCode.CHANGE_MISMATCH, FindingCode.PRICE_MISMATCH,
                FindingCode.AS_OF_MISMATCH, FindingCode.CURRENCY_MISMATCH, FindingCode.SIGN_MISMATCH,
                FindingCode.INCONSISTENT_CHANGE, FindingCode.NON_POSITIVE_PRICE, FindingCode.DUPLICATE_TICKER,
                FindingCode.MISSING_EXPECTED_TICKER, FindingCode.FUTURE_AS_OF, FindingCode.EMPTY_INPUT,
                FindingCode.MISSING_EXPECTED_CURRENCY, FindingCode.UNKNOWN_CURRENCY, FindingCode.ASSUMED_LOCALE}) {
            assertTrue(seen.contains(code), "no synthetic report produces " + code + " (seen " + seen + ")");
        }
    }
}
