package com.portfolio.explain;

import com.portfolio.dq.io.CaseLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
        assertEquals("[TICKER(SYN-DLTA), NUMBER(+2.20%), NUMBER(-2.11%), DATE(Dec 4, 2026), DATE(2026-12-04), NUMBER(1,198.40), "
                + "CURRENCY(USD), CURRENCY(\u20AC), NUMBER(5)]", m.toString());
        assertEquals("1198.40", m.get(5).canonical());
        assertTrue(m.get(2).signed());
        assertTrue(m.get(2).percent());
        assertEquals("2026-12-04", m.get(3).canonical());
    }

    /** Added after review (R-01, R-04): signs in every common form, and facts that cannot be checked are reported. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "shows \u20132.20%|-2.20|true", "shows \u22122.20%|-2.20|true", "shows \uFE632.20%|-2.20|true",
            "shows \uFF0D2.20%|-2.20|true", "shows \u20102.20%|-2.20|true", "shows (2.20)%|-2.20|true",
            "shows (2.20)|-2.20|true", "shows minus 2.20 percent|-2.20|true", "shows plus 2.20%|2.20|true",
            "shows (+2.20%) today's|2.20|true", "shows 2.20%|2.20|false", "(17 days)|17|false"})
    void signsAreReadInEveryCommonForm(String text, String value, boolean signed) {
        MentionExtractor.Mention n = MentionExtractor.extract(text, List.of()).stream()
                .filter(x -> x.type() == MentionExtractor.Type.NUMBER).findFirst().orElseThrow();
        assertEquals(0, n.number().compareTo(new BigDecimal(value)), n::toString);
        assertEquals(signed, n.signed(), n::toString);
    }

    @ParameterizedTest
    @ValueSource(strings = {"nine percent", "a fall of twenty", "\uFF19.\uFF19\uFF19%", "Dec 20th", "20 December",
            "December 2026", "12/20/2026", "18.12.2026", "today", "next week", "5 dollars", "$5", "\u00A55", "3rd"})
    void factsThatCannotBeCheckedAreUncheckable(String text) {
        List<MentionExtractor.Mention> m = MentionExtractor.extract(text, List.of());
        assertTrue(m.stream().anyMatch(x -> x.type() == MentionExtractor.Type.UNCHECKABLE), () -> text + " -> " + m);
    }

    @Test
    void currenciesTickersAndMarkersInAnyCase() {
        MentionExtractor.Extraction x = MentionExtractor.analyse(
                "syn-dlta [UI-S-04.symbol] in usd, eur, C$, S$, US$, euros and yen; SYN-ZULU too.",
                List.of("UI-S-04"), List.of("SYN-DLTA", "SYN-ECHO"));
        assertEquals("[TICKER(syn-dlta), CURRENCY(usd), CURRENCY(eur), CURRENCY(C$), CURRENCY(S$), CURRENCY(US$), "
                + "CURRENCY(euros), CURRENCY(yen), TICKER(SYN-ZULU)]", x.mentions().toString());
        assertEquals(List.of("SYN-DLTA", "USD", "EUR", "CAD", "SGD", "USD", "EUR", "JPY", "SYN-ZULU"),
                x.mentions().stream().map(MentionExtractor.Mention::canonical).collect(Collectors.toList()));
        assertEquals("[[UI-S-04.symbol]]", x.markers().toString());
        assertTrue(x.masked().substring(x.markers().get(0).start(), x.markers().get(0).end()).isBlank(), "marker blanked in place");
        assertEquals(x.masked().length(), "syn-dlta [UI-S-04.symbol] in usd, eur, C$, S$, US$, euros and yen; SYN-ZULU too.".length());
        assertTrue(MentionExtractor.extract("the 3-day limit", List.of()).get(0).number().compareTo(new BigDecimal("3")) == 0);
        assertTrue(MentionExtractor.extract("", List.of()).isEmpty());
        assertEquals(MentionExtractor.Type.UNCHECKABLE, MentionExtractor.extract("on 2026-13-45", List.of()).get(0).type());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Consider buying SYN-DLTA.", "SYN-DLTA looks undervalued.", "Analysts expect it to outperform.",
            "We recommend trimming.", "The price target is 300.", "It will rise tomorrow.", "Prices are expected to fall.",
            "This is a buying opportunity.", "Investors should wait.", "A bearish signal.", "We forecast a rebound.",
            "You should hold SYN-ALFA.", "Set a stop-loss.", "Sell now.",
            // added after review (R-06)
            "SYN-DLTA will probably rise.", "SYN-DLTA should bounce back next week.", "We expect SYN-DLTA to go higher.",
            "Consider reducing exposure to SYN-DLTA.", "Now may be a good time to add SYN-DLTA to your position.",
            "Holders may want to trim their position.", "It would be prudent to lighten up.", "SYN-DLTA looks cheap here.",
            "Consider rotating out of SYN-DLTA.", "You could exit SYN-DLTA.", "Now is a good time to get into SYN-DLTA.",
            "SYN-DLTA is a strong long.", "A purchase of SYN-DLTA is advisable.", "It could go down tomorrow."})
    void adviceAndForecastLanguageIsDenied(String text) {
        assertTrue(!AdvicePolicy.hits(text).isEmpty(), text);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "The snapshot is 17 days old; the threshold is 3 days.", "SYN-DLTA shows +2.20% on the page.",
            "The data must hold for every row.", "The investigation found a currency mismatch.",
            "SYN-ECHO is quoted in EUR, but the watchlist expects USD.",
            "SYN-DLTA shows a change of +2.20% on the page, while the reference feed shows -2.11% for the same day.",
            "The page snapshot is dated 2026-12-04, 17 days before the reference date 2026-12-21.",
            "The as-of date and a price are missing, so no values can be explained.",
            "SYN-DLTA shows a price of -12.60, which is not positive.", "The exit code of the run is 1.",
            "SYN-BRVO is marked 'down' while its change % is +0.78%."})
    void neutralDataQualityLanguageIsAllowed(String text) {
        assertEquals(List.of(), AdvicePolicy.hits(text), text);
    }

    @Test
    void strictExplanationSchema() {
        String good = ExplanationJson.toJson(new TemplateExplainer().explain(
                CaseLoader.load(CaseLoader.fixturesRoot(), "fresh-2026-12-18").validate()));
        ExplanationJson.parse(good, "good");
        assertSchemaError(good.replace("\"summary\"", "\"recommendation\": \"buy\",\n  \"summary\""), "unknown field(s) [recommendation]");
        assertSchemaError(good.replace("grounded-explanation/v2", "grounded-explanation/v0"), "schema_version must be");
        assertSchemaError(good.replace("\"EXPLAINED\"", "\"MAYBE\""), "status must be EXPLAINED or ABSTAIN");
        assertSchemaError(good.replace("\"model_call\": false", "\"model_call\": \"no\""), "model_call (boolean) is required");
        assertSchemaError(good.replace("\"value\": \"2026-12-18\"", "\"value\": {\"v\": \"2026-12-18\"}"), "must be a string or number");
        assertSchemaError(good.replace("\"value\": \"2026-12-18\"", "\"price_target\": \"2026-12-18\""), "unknown field(s) [price_target]");
        assertSchemaError("[]", "top-level JSON object expected");
        assertSchemaError("{", "not valid JSON");
    }

    private static void assertSchemaError(String json, String expected) {
        ExplanationJson.SchemaException e = assertThrows(ExplanationJson.SchemaException.class,
                () -> ExplanationJson.parse(json, "doc"));
        assertTrue(e.getMessage().contains(expected), () -> "'" + e.getMessage() + "' should contain '" + expected + "'");
    }
}
