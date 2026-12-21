package com.portfolio.dq;

import com.portfolio.dq.io.CaseFixture;
import com.portfolio.dq.io.CaseLoader;
import com.portfolio.dq.model.ParsedQuote;
import com.portfolio.dq.validate.Finding;
import com.portfolio.dq.validate.ValidationReport;
import com.portfolio.dq.validate.Verdict;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Regression proof over the versioned synthetic dataset: the validator must reproduce every case label exactly. */
class FixtureDatasetTest {

    private static final java.nio.file.Path ROOT = CaseLoader.fixturesRoot();

    @TestFactory
    Stream<DynamicTest> everyCaseMatchesItsLabels() {
        return CaseLoader.loadAll(ROOT).stream().map(c -> DynamicTest.dynamicTest(c.caseId(), () -> {
            ValidationReport r = c.validate();
            assertEquals(c.labels().expectedVerdict(), r.verdict().name(), r.summaryLine());
            assertEquals(c.labels().expectedErrorCodes(), r.errorCodes(), r.summaryLine());
        }));
    }

    @Test
    void staleMismatchFindingsCiteTheExactRows() {
        ValidationReport r = CaseLoader.load(ROOT, "stale-mismatch-2026-12-04").validate();
        List<String> lines = r.findings().stream()
                .map(f -> f.findingId() + " " + f.code() + " " + f.scope() + " " + f.evidenceRowIds() + " " + f.expected() + " -> " + f.actual())
                .collect(Collectors.toList());
        assertEquals(List.of(
                "F-01 STALE_SNAPSHOT UI [UI-S-00, POLICY] age <= 3 days -> age 17 days",
                "F-02 CURRENCY_MISMATCH UI_VS_WATCHLIST [UI-S-05, WL-05] USD -> EUR",
                "F-03 SIGN_MISMATCH UI_VS_FEED [UI-S-04, FD-S-04] -2.11 -> +2.20"), lines);
        Finding stale = r.findings().get(0);
        assertEquals("17", stale.facts().get("age_days"));
        assertEquals("2026-12-04", stale.facts().get("as_of"));
    }

    @Test
    void freshCaseIsExactlyAtTheStalenessLimitAndReportsPositiveMovers() {
        ValidationReport r = CaseLoader.load(ROOT, "fresh-2026-12-18").validate();
        assertEquals(Verdict.PASS, r.verdict());
        assertEquals(Long.valueOf(3), r.uiAgeDays());
        assertEquals("[SYN-ALFA(UI-F-01, 1.01%), SYN-CHRL(UI-F-03, 0.40%)]", r.positiveMovers().toString());
        assertEquals(6, r.membership().present().size());
    }

    @Test
    void germanFormattingParsesToTheCanonicalFeedValues() {
        CaseFixture c = CaseLoader.load(ROOT, "fresh-de-DE-2026-12-18");
        ValidationReport r = c.validate();
        assertEquals(Verdict.PASS, r.verdict(), r.summaryLine());
        for (int i = 0; i < r.ui().quotes().size(); i++) {
            ParsedQuote u = r.ui().quotes().get(i);
            ParsedQuote f = r.feed().quotes().get(i);
            assertEquals(0, u.price().value().compareTo(f.price().value()), u.rowId() + " price");
            assertEquals(0, u.change().value().compareTo(f.change().value()), u.rowId() + " change");
            assertEquals(0, u.changePercent().value().compareTo(f.changePercent().value()), u.rowId() + " change %");
            assertEquals(f.currency().value(), u.currency().value(), u.rowId() + " currency");
        }
    }

    @Test
    void missingDataCaseRequiresAbstention() {
        ValidationReport r = CaseLoader.load(ROOT, "missing-data-2026-12-18").validate();
        assertTrue(r.hasMissingPriceOrDate());
        assertEquals(List.of("WD-02", "WD-04"), r.findings().get(0).evidenceRowIds());
    }

    @Test
    void signErrorCaseParsesAccountingNegativeWithoutAFinding() {
        ValidationReport r = CaseLoader.load(ROOT, "sign-error-2026-12-18").validate();
        assertEquals(List.of("SYN-BRVO", "SYN-FXTR"), r.errors().stream().map(Finding::symbol).collect(Collectors.toList()));
        assertEquals("-6.82", r.ui().quotes().get(3).change().value().toPlainString());
    }
}
