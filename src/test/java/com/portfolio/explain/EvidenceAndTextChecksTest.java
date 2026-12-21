package com.portfolio.explain;

import com.portfolio.dq.io.CaseLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EvidenceAndTextChecksTest {

    private static EvidenceIndex index(String caseId) {
        return EvidenceIndex.from(CaseLoader.load(CaseLoader.fixturesRoot(), caseId).validate());
    }

    @Test
    void indexHoldsTypedRowsWithProvenance() {
        EvidenceIndex ix = index("stale-mismatch-2026-12-04");
        assertEquals("2.20", ix.row("UI-S-04").field("change_percent").canonical());
        assertEquals("-2.11", ix.row("FD-S-04").field("change_percent").canonical());
        assertEquals("feed.json#$.rows[3]", ix.row("FD-S-04").source());
        assertEquals(EvidenceValue.Kind.INTEGER, ix.row("F-01").field("age_days").kind());
        assertEquals("17", ix.row("F-01").field("age_days").canonical());
        assertEquals("FAIL", ix.row("REPORT").field("verdict").canonical());
        assertEquals("USD", ix.row("WL-05").field("currency").canonical());
        assertEquals(EvidenceIndex.RowKind.FEED_META, ix.row("FD-S-00").kind());
        EvidenceIndex missing = index("missing-data-2026-12-18");
        assertTrue(missing.row("UI-M-03").field("price").isMissing());
        assertTrue(missing.row("UI-M-00").field("as_of").isMissing());
        assertTrue(missing.row("REPORT").field("ui_age_days").isMissing());
    }

    @Test
    void typedComparison() {
        EvidenceValue pct = EvidenceValue.decimal(new BigDecimal("-2.11"));
        assertNull(pct.mismatch("-2.110"));
        assertEquals("cited 2.11, evidence -2.11", pct.mismatch("2.11"));
        assertEquals("cited +2.11, evidence -2.11", pct.mismatch("+2.11"));
        assertTrue(pct.mismatch("-2,11").contains("not a canonical number"));
        assertTrue(pct.mismatch(null).contains("cited no value"));
        assertNull(EvidenceValue.currency("EUR").mismatch("EUR"));
        assertEquals("cited eur, evidence EUR", EvidenceValue.currency("EUR").mismatch("eur"));
        assertNull(EvidenceValue.date(LocalDate.of(2026, 12, 4)).mismatch("2026-12-04"));
        assertTrue(EvidenceValue.date(LocalDate.of(2026, 12, 4)).mismatch("Dec 4, 2026").contains("not an ISO date"));
        assertNull(EvidenceValue.symbol("SYN-ALFA").mismatch(" syn-alfa "));
        assertNull(EvidenceValue.decimal(null).mismatch(null), "citing a missing value as null is exact");
        assertTrue(EvidenceValue.decimal(null).mismatch("45.05").contains("evidence has no value"));
    }

    @Test
    void mentionsSkipKnownIdsAndCaptureSigns() {
        List<MentionExtractor.Mention> m = MentionExtractor.extract(
                "F-03 SIGN_MISMATCH: SYN-DLTA (UI-S-04) shows +2.20% vs -2.11% on Dec 4, 2026 (2026-12-04), 1,198.40 USD, \u20AC5 in the UI.",
                List.of("F-03", "SIGN_MISMATCH", "UI-S-04"));
        assertEquals("[DATE(2026-12-04), DATE(Dec 4, 2026), CURRENCY(USD), CURRENCY(\u20AC), TICKER(SYN-DLTA), NUMBER(+2.20), "
                + "NUMBER(-2.11), NUMBER(1,198.40), NUMBER(5)]", m.toString());
        assertEquals("1198.40", m.get(7).canonical());
        assertTrue(m.get(5).signed());
        assertEquals("2026-12-04", m.get(1).canonical());
    }

    @Test
    void directionWordsAreReadForUnsignedNumbers() {
        List<MentionExtractor.Mention> m = MentionExtractor.extract("It fell 2.11% after it rose 1.01%, and 3 days passed.", List.of());
        assertEquals(List.of(-1, 1, 0), m.stream().map(MentionExtractor.Mention::directionHint).collect(Collectors.toList()));
        assertTrue(MentionExtractor.extract("the 3-day limit", List.of()).get(0).number().compareTo(new BigDecimal("3")) == 0);
        assertTrue(MentionExtractor.extract("", List.of()).isEmpty());
        assertEquals("invalid:2026-13-45", MentionExtractor.extract("on 2026-13-45", List.of()).get(0).canonical());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Consider buying SYN-DLTA.", "SYN-DLTA looks undervalued.", "Analysts expect it to outperform.",
            "We recommend trimming.", "The price target is 300.", "It will rise tomorrow.", "Prices are expected to fall.",
            "This is a buying opportunity.", "Investors should wait.", "A bearish signal.", "We forecast a rebound.",
            "You should hold SYN-ALFA.", "Set a stop-loss.", "Sell now."})
    void adviceAndForecastLanguageIsDenied(String text) {
        assertTrue(!AdvicePolicy.hits(text).isEmpty(), text);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "The snapshot is 17 days old; the threshold is 3 days.", "SYN-DLTA shows +2.20% on the page.",
            "The data must hold for every row.", "The investigation found a currency mismatch.",
            "SYN-ECHO is quoted in EUR, but the watchlist expects USD."})
    void neutralDataQualityLanguageIsAllowed(String text) {
        assertEquals(List.of(), AdvicePolicy.hits(text), text);
    }

    @Test
    void strictExplanationSchema() {
        String good = ExplanationJson.toJson(new TemplateExplainer().explain(
                CaseLoader.load(CaseLoader.fixturesRoot(), "fresh-2026-12-18").validate()));
        ExplanationJson.parse(good, "good");
        assertSchemaError(good.replace("\"summary\"", "\"recommendation\": \"buy\",\n  \"summary\""), "unknown field(s) [recommendation]");
        assertSchemaError(good.replace("grounded-explanation/v1", "grounded-explanation/v0"), "schema_version must be");
        assertSchemaError(good.replace("\"EXPLAINED\"", "\"MAYBE\""), "status must be EXPLAINED or ABSTAIN");
        assertSchemaError(good.replace("\"model_call\": false", "\"model_call\": \"no\""), "model_call (boolean) is required");
        assertSchemaError(good.replace("\"value\": \"PASS\"", "\"value\": {\"v\": \"PASS\"}"), "must be a string or number");
        assertSchemaError(good.replace("\"value\": \"PASS\"", "\"price_target\": \"PASS\""), "unknown field(s) [price_target]");
        assertSchemaError("[]", "top-level JSON object expected");
        assertSchemaError("{", "not valid JSON");
    }

    private static void assertSchemaError(String json, String expected) {
        ExplanationJson.SchemaException e = assertThrows(ExplanationJson.SchemaException.class,
                () -> ExplanationJson.parse(json, "doc"));
        assertTrue(e.getMessage().contains(expected), () -> "'" + e.getMessage() + "' should contain '" + expected + "'");
    }
}
