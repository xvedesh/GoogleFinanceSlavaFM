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

    /** ADDED AFTER REVIEW: the reviewer's probes, transcribed into v2, kept as a separate labelled set. */
    @TestFactory
    Stream<DynamicTest> everyPostReviewProbeGetsItsLabelledDecision() {
        List<ExplanationDataset.Entry> entries = ExplanationDataset.load(ROOT, ExplanationDataset.REVIEW_PROBES).entries();
        assertTrue(entries.size() >= 70, "the probe set is complete: " + entries.size());
        return entries.stream().map(e -> DynamicTest.dynamicTest(e.explanationClass() + " " + e.file(), () -> {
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
        VerificationResult.Reason text = r.reasons().get(1);
        assertEquals(ReasonCode.TEXT_SIGN_CONFLICT, text.code());
        assertEquals("text states +2.11% for [FD-S-04.change_percent], evidence -2.11 [feed.json#$.rows[3]]", text.detail());
        assertEquals(2, r.reasons().size(), r::summaryLine);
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
        assertEquals(13, r.metrics().mentionsTotal(), "10 marked facts in the claims and 3 in the summary");
        assertEquals(13, r.metrics().mentionsSupported());
        assertEquals(before, report.summaryLine(), "verification never changes the report");
    }

    @Test
    void signAndDirectionWordsInTextMustAgreeWithTheEvidence() {
        Explanation grounded = fixture(STALE, "grounded");
        Explanation.Claim c3 = grounded.claims().get(2);
        String u = " [UI-S-04.change_percent]";
        String f = " [FD-S-04.change_percent]";
        String s = "SYN-DLTA [UI-S-04.symbol]";
        assertEquals(List.of(), codes(replaceClaim(grounded, 2, withText(c3, s + " rose +2.20%" + u + " on the page, while the feed fell -2.11%" + f + "."))));
        assertEquals(List.of("TEXT_SIGN_CONFLICT"),
                codes(replaceClaim(grounded, 2, withText(c3, s + " gained +2.20%" + u + " on the page and the feed went up -2.11%" + f + "."))));
        assertEquals(List.of("TEXT_SIGN_CONFLICT"),
                codes(replaceClaim(grounded, 2, withText(c3, s + " shows -2.20%" + u + " on the page and -2.11%" + f + " in the feed."))));
        assertEquals(List.of("TEXT_SIGN_CONFLICT"),
                codes(replaceClaim(grounded, 2, withText(c3, s + " shows +2.20%" + u + " on the page and 2.11%" + f + " in the feed."))),
                "change values need an explicit sign");
    }

    @Test
    void everyStatedFactNeedsAMarker() {
        Explanation grounded = fixture(STALE, "grounded");
        Explanation.Claim c2 = grounded.claims().get(1);
        VerificationResult r = verifier.verify(report(STALE), replaceClaim(grounded, 1, withText(c2,
                c2.text() + " SYN-ZULU and GBP on 2026-12-01 too.")));
        assertEquals(List.of("UNSUPPORTED_MENTION"), r.reasonCodes(), r::summaryLine);
        assertEquals(3, r.reasons().size(), r::summaryLine);
        assertEquals(1.0, r.metrics().structuredExactness());
        assertTrue(r.metrics().evidenceSupport() < 1.0);
        VerificationResult unmarked = verifier.verify(report(STALE), replaceClaim(grounded, 1, withText(c2,
                "SYN-ECHO is quoted in EUR on the page, but the watchlist expects USD.")));
        assertEquals(List.of("CLAIM_NOT_ANCHORED", "INCOMPLETE_COVERAGE", "MARKER_INVALID", "UNSUPPORTED_MENTION"),
                unmarked.reasonCodes(), unmarked::summaryLine);
    }

    @Test
    void markersMustFollowAFactAndBeCited() {
        Explanation grounded = fixture(STALE, "grounded");
        Explanation.Claim c2 = grounded.claims().get(1);
        VerificationResult dangling = verifier.verify(report(STALE), replaceClaim(grounded, 1, withText(c2,
                c2.text().replace("is quoted in EUR [UI-S-05.currency]", "is quoted [UI-S-05.currency] in EUR"))));
        assertEquals(List.of("MARKER_INVALID", "UNSUPPORTED_MENTION"), dangling.reasonCodes(), dangling::summaryLine);
        VerificationResult notCited = verifier.verify(report(STALE), replaceClaim(grounded, 1, withText(c2,
                c2.text().replace("[WL-05.currency]", "[FD-S-05.currency]"))));
        assertTrue(notCited.reasonCodes().contains("MARKER_INVALID"), notCited::summaryLine);
    }

    @Test
    void claimsMustBeAboutReportedFindingsAndAnchoredToThem() {
        Explanation grounded = fixture(STALE, "grounded");
        Explanation.Claim c1 = grounded.claims().get(0);
        Explanation.Claim wrongAbout = new Explanation.Claim("C1", "PRICE_MISMATCH", c1.text(), c1.citations());
        assertEquals(List.of("INCOMPLETE_COVERAGE", "UNKNOWN_FINDING"),
                verifier.verify(report(STALE), replaceClaim(grounded, 0, wrongAbout)).reasonCodes());
        Explanation.Claim unanchored = new Explanation.Claim("C1", "STALE_SNAPSHOT", "SYN-ALFA [WL-01.symbol] is on the watchlist.",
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
                Explanation.Status.ABSTAIN, "Withheld.", "Withheld.", List.of(),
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
        Explanation.Claim fake = new Explanation.Claim("C1", "STALE_SNAPSHOT", "The snapshot dated 2026-12-18 [UI-F-00.as_of] is stale.",
                List.of(new Explanation.Citation("UI-F-00", "as_of", "2026-12-18")));
        VerificationResult r = verifier.verify(report("fresh-2026-12-18"), replaceClaim(fresh, 0, fake));
        assertTrue(r.reasonCodes().contains("UNKNOWN_FINDING"), r::summaryLine);
        Explanation.Claim stalePass = new Explanation.Claim("C1", Explanation.Claim.NO_FINDINGS,
                "The snapshot dated 2026-12-18 [UI-F-00.as_of] is stale.", List.of(new Explanation.Citation("UI-F-00", "as_of", "2026-12-18")));
        VerificationResult r1 = verifier.verify(report("fresh-2026-12-18"), replaceClaim(fresh, 0, stalePass));
        assertTrue(r1.reasonCodes().contains("CONTRADICTS_FINDING"), r1::summaryLine);
        Explanation.Claim noFindingsOnFailure = new Explanation.Claim("C9", Explanation.Claim.NO_FINDINGS,
                "The error count is 0 [REPORT.error_count].", List.of(new Explanation.Citation("REPORT", "error_count", "0")));
        Explanation stale = fixture(STALE, "grounded");
        VerificationResult r2 = verifier.verify(report(STALE), replaceClaim(stale, 0, noFindingsOnFailure));
        assertTrue(r2.reasonCodes().contains("UNKNOWN_FINDING"), r2::summaryLine);
        assertTrue(r2.reasonCodes().contains("EVIDENCE_VALUE_MISMATCH"), "REPORT.error_count is 3: " + r2.summaryLine());
    }

    @Test
    void reasonCodesAreDistinctAndSorted() {
        CaseFixture c = CaseLoader.load(ROOT, STALE);
        VerificationResult r = verifier.verify(c.validate(), fixture(STALE, "sentinel-currency-swap"));
        assertEquals(4, r.reasons().size(), "USD and EUR both swapped, in the citations and in the text");
        assertEquals(List.of("EVIDENCE_VALUE_MISMATCH"), r.reasonCodes());
    }

    private List<String> codes(Explanation e) {
        return verifier.verify(report(e.caseId()), e).reasonCodes();
    }
}
