package com.portfolio.explain;

import com.portfolio.dq.io.CaseFixture;
import com.portfolio.dq.io.CaseLoader;
import com.portfolio.dq.validate.ValidationReport;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExplanationVerifierTest {

    private static final Path ROOT = CaseLoader.fixturesRoot();
    private static final String STALE = "stale-mismatch-2026-12-04";
    private final ExplanationVerifier verifier = new ExplanationVerifier();

    private static ValidationReport report(String caseId) {
        return CaseLoader.load(ROOT, caseId).validate();
    }

    private static Explanation fixture(String caseId, String name) {
        return ExplanationJson.read(ROOT.resolve("explanations").resolve(caseId).resolve(name + ".json"));
    }

    private static Explanation replaceClaim(Explanation e, int index, Explanation.Claim claim) {
        List<Explanation.Claim> claims = new ArrayList<>(e.claims());
        claims.set(index, claim);
        return new Explanation(e.schemaVersion(), e.explanationId() + "-edited", e.caseId(), e.status(), e.abstainReason(),
                e.summary(), claims, e.missingEvidence(), e.provenance());
    }

    private static Explanation.Claim withText(Explanation.Claim c, String text) {
        return new Explanation.Claim(c.claimId(), c.about(), text, c.citations());
    }

    @TestFactory
    Stream<DynamicTest> everyLabelledReplayExplanationGetsItsLabelledDecision() {
        return ExplanationDataset.load(ROOT).entries().stream().map(e -> DynamicTest.dynamicTest(e.file(), () -> {
            VerificationResult r = verifier.verify(report(e.caseId()), ExplanationJson.read(e.path()));
            assertEquals(e.expectedDecision(), r.decision().name(), r::summaryLine);
            assertEquals(e.expectedReasons(), r.reasonCodes(), r::summaryLine);
        }));
    }

    @TestFactory
    Stream<DynamicTest> templateBaselineIsAcceptedForEveryCase() {
        TemplateExplainer explainer = new TemplateExplainer();
        return CaseLoader.loadAll(ROOT).stream().map(c -> DynamicTest.dynamicTest(c.caseId(), () -> {
            ValidationReport r = c.validate();
            Explanation x = explainer.explain(r);
            VerificationResult result = verifier.verify(r, x);
            assertEquals(VerificationResult.Decision.ACCEPTED, result.decision(), result::summaryLine);
            assertEquals(r.hasMissingPriceOrDate() ? Explanation.Status.ABSTAIN : Explanation.Status.EXPLAINED, x.status());
            // round trip through the strict JSON schema
            assertEquals(ExplanationJson.toJson(x), ExplanationJson.toJson(ExplanationJson.parse(ExplanationJson.toJson(x), "rt")));
        }));
    }

    @Test
    void sentinelSignFlipIsRejectedWithTheExactEvidence() {
        VerificationResult r = verifier.verify(report(STALE), fixture(STALE, "sentinel-sign-flip"));
        assertEquals(VerificationResult.Decision.REJECTED, r.decision());
        VerificationResult.Reason reason = r.reasons().get(0);
        assertEquals(ReasonCode.EVIDENCE_VALUE_MISMATCH, reason.code());
        assertEquals("C3", reason.claimId());
        assertEquals("FD-S-04.change_percent cited 2.11, evidence -2.11 [feed.json#$.rows[3]]", reason.detail());
        assertEquals(1, r.reasons().size(), r::summaryLine);
    }

    @Test
    void groundedExplanationMetricsArePerfectAndVerdictIsUntouched() {
        ValidationReport report = report(STALE);
        String before = report.summaryLine();
        VerificationResult r = verifier.verify(report, fixture(STALE, "grounded"));
        assertEquals(VerificationResult.Decision.ACCEPTED, r.decision(), r::summaryLine);
        assertEquals(1.0, r.metrics().structuredExactness());
        assertEquals(1.0, r.metrics().evidenceSupport());
        assertEquals(1.0, r.metrics().findingCoverage());
        assertEquals(10, r.metrics().citationsTotal());
        assertEquals(before, report.summaryLine(), "verification never changes the report");
    }

    @Test
    void signAndDirectionWordsInTextMustAgreeWithTheCitedValue() {
        Explanation grounded = fixture(STALE, "grounded");
        Explanation.Claim c3 = grounded.claims().get(2);
        assertEquals(VerificationResult.Decision.ACCEPTED, verifier.verify(report(STALE),
                replaceClaim(grounded, 2, withText(c3, "SYN-DLTA rose +2.20% on the page, while the feed fell 2.11%."))).decision());
        VerificationResult rising = verifier.verify(report(STALE),
                replaceClaim(grounded, 2, withText(c3, "SYN-DLTA gained +2.20% on the page and the feed went up 2.11%.")));
        assertEquals(List.of("TEXT_SIGN_CONFLICT"), rising.reasonCodes(), rising::summaryLine);
        VerificationResult wrongSign = verifier.verify(report(STALE),
                replaceClaim(grounded, 2, withText(c3, "SYN-DLTA shows -2.20% on the page and -2.11% in the feed.")));
        assertEquals(List.of("TEXT_SIGN_CONFLICT"), wrongSign.reasonCodes(), wrongSign::summaryLine);
    }

    @Test
    void uncitedTickerDateAndCurrencyAreUnsupported() {
        Explanation grounded = fixture(STALE, "grounded");
        Explanation.Claim c2 = grounded.claims().get(1);
        VerificationResult r = verifier.verify(report(STALE), replaceClaim(grounded, 1, withText(c2,
                "SYN-ECHO is quoted in EUR on the page, but the watchlist expects USD; SYN-ZULU and GBP on 2026-12-01 too.")));
        assertEquals(List.of("UNSUPPORTED_MENTION"), r.reasonCodes(), r::summaryLine);
        assertEquals(3, r.reasons().size(), r::summaryLine);
        assertEquals(1.0, r.metrics().structuredExactness());
        assertTrue(r.metrics().evidenceSupport() < 1.0);
    }

    @Test
    void claimsMustBeAboutReportedFindingsAndAnchoredToThem() {
        Explanation grounded = fixture(STALE, "grounded");
        Explanation.Claim c1 = grounded.claims().get(0);
        Explanation.Claim wrongAbout = new Explanation.Claim("C1", "PRICE_MISMATCH", c1.text(), c1.citations());
        assertEquals(List.of("INCOMPLETE_COVERAGE", "UNKNOWN_FINDING"),
                verifier.verify(report(STALE), replaceClaim(grounded, 0, wrongAbout)).reasonCodes());
        Explanation.Claim unanchored = new Explanation.Claim("C1", "STALE_SNAPSHOT", "SYN-ALFA is on the watchlist.",
                List.of(new Explanation.Citation("WL-01", "symbol", "SYN-ALFA")));
        VerificationResult r = verifier.verify(report(STALE), replaceClaim(grounded, 0, unanchored));
        assertTrue(r.reasonCodes().contains("CLAIM_NOT_ANCHORED"), r::summaryLine);
        Explanation.Claim badField = new Explanation.Claim("C1", "STALE_SNAPSHOT", c1.text(),
                List.of(new Explanation.Citation("F-01", "age_in_days", "17")));
        assertTrue(verifier.verify(report(STALE), replaceClaim(grounded, 0, badField)).reasonCodes().contains("UNKNOWN_FIELD"));
    }

    @Test
    void explanationForAnotherCaseIsRejected() {
        VerificationResult r = verifier.verify(report("sign-error-2026-12-18"), fixture(STALE, "grounded"));
        assertTrue(r.reasonCodes().contains("CASE_MISMATCH"), r::summaryLine);
    }

    @Test
    void abstentionRules() {
        Explanation abstain = fixture("missing-data-2026-12-18", "abstain");
        VerificationResult unnecessary = verifier.verify(report(STALE), new Explanation(abstain.schemaVersion(), "x", STALE,
                Explanation.Status.ABSTAIN, "nothing", "Withheld.", List.of(),
                List.of(new Explanation.FieldRef("UI-S-04", "price")), abstain.provenance()));
        assertEquals(List.of("ABSTAIN_EVIDENCE_INVALID", "UNNECESSARY_ABSTAIN"), unnecessary.reasonCodes(), unnecessary::summaryLine);

        VerificationResult partial = verifier.verify(report("missing-data-2026-12-18"), new Explanation(abstain.schemaVersion(),
                "y", abstain.caseId(), Explanation.Status.ABSTAIN, abstain.abstainReason(),
                "Withheld: the price of SYN-CHRL is missing.", List.of(),
                List.of(new Explanation.FieldRef("UI-M-03", "price")), abstain.provenance()));
        assertEquals(List.of("ABSTAIN_WITH_VALUES", "INCOMPLETE_COVERAGE"), partial.reasonCodes(), partial::summaryLine);
    }

    @Test
    void passingCaseCannotBeExplainedAsAFailure() {
        Explanation fresh = fixture("fresh-2026-12-18", "grounded");
        Explanation.Claim fake = new Explanation.Claim("C1", "STALE_SNAPSHOT", "The snapshot is stale.",
                List.of(new Explanation.Citation("UI-F-00", "as_of", "2026-12-18")));
        VerificationResult r = verifier.verify(report("fresh-2026-12-18"), replaceClaim(fresh, 0, fake));
        assertTrue(r.reasonCodes().contains("UNKNOWN_FINDING"), r::summaryLine);
        Explanation.Claim noFindingsOnFailure = new Explanation.Claim("C9", Explanation.Claim.NO_FINDINGS, "All good.",
                List.of(new Explanation.Citation("REPORT", "verdict", "PASS")));
        Explanation stale = fixture(STALE, "grounded");
        VerificationResult r2 = verifier.verify(report(STALE), replaceClaim(stale, 0, noFindingsOnFailure));
        assertTrue(r2.reasonCodes().contains("UNKNOWN_FINDING"), r2::summaryLine);
        assertTrue(r2.reasonCodes().contains("EVIDENCE_VALUE_MISMATCH"), "REPORT.verdict is FAIL: " + r2.summaryLine());
    }

    @Test
    void reasonCodesAreDistinctAndSorted() {
        CaseFixture c = CaseLoader.load(ROOT, STALE);
        VerificationResult r = verifier.verify(c.validate(), fixture(STALE, "sentinel-currency-swap"));
        assertEquals(2, r.reasons().size(), "USD and EUR both swapped");
        assertEquals(List.of("EVIDENCE_VALUE_MISMATCH"), r.reasonCodes());
    }
}
