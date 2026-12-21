package com.portfolio.dq.parse;

import com.portfolio.dq.TestData;
import com.portfolio.dq.model.Direction;
import com.portfolio.dq.model.ParsedQuote;
import com.portfolio.dq.model.ParsedValue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MoneyAndDateParserTest {

    @ParameterizedTest(name = "{1}: \"{0}\" = {2} {3}")
    @CsvSource(delimiter = '|', quoteCharacter = '"', value = {
            "$1,234.50|en-US|1234.50|USD",
            "US$5.00|en-US|5.00|USD",
            "CA$12.00|en-US|12.00|CAD",
            "A$7.25|en-US|7.25|AUD",
            "\u20AC98.10|en-US|98.10|EUR",
            "\u00A345.00|en-GB|45.00|GBP",
            "12.00 USD|en-US|12.00|USD",
            "CHF 1'234.50|de-CH|1234.50|CHF",
            "1.234,50\u00A0\u20AC|de-DE|1234.50|EUR",
            "1.234,50 \u20AC|de-DE|1234.50|EUR",
            "1 234,50\u202F\u20AC|fr-FR|1234.50|EUR",
            "-$5.00|en-US|-5.00|USD",
            "\u00A51,200|en-US|1200|JPY",
            "CN\u00A51,200|en-US|1200|CNY"
    })
    void splitsAmountAndCurrency(String raw, String tag, String amount, String currency) {
        MoneyParser.Money m = MoneyParser.parse(raw, NumberFormatSpec.forTag(tag));
        assertTrue(m.amount().isOk(), () -> raw + " -> " + m.amount());
        assertEquals(0, new BigDecimal(amount).compareTo(m.amount().value()));
        assertEquals(currency, m.currency().value());
    }

    @Test
    void currencyAbsentOrAmbiguousIsNotGuessed() {
        MoneyParser.Money noSymbol = MoneyParser.parse("1,234.50", NumberFormatSpec.forTag("en-US"));
        assertTrue(noSymbol.amount().isOk());
        assertEquals(ParsedValue.Status.MISSING, noSymbol.currency().status());

        MoneyParser.Money twice = MoneyParser.parse("USD 5 EUR", NumberFormatSpec.forTag("en-US"));
        assertEquals(ParsedValue.Status.INVALID, twice.amount().status());

        MoneyParser.Money symbolOnly = MoneyParser.parse("$", NumberFormatSpec.forTag("en-US"));
        assertEquals(ParsedValue.Status.INVALID, symbolOnly.amount().status());

        MoneyParser.Money dash = MoneyParser.parse("\u2014", NumberFormatSpec.forTag("en-US"));
        assertEquals(ParsedValue.Status.MISSING, dash.amount().status());
        assertEquals(ParsedValue.Status.MISSING, dash.currency().status());
    }

    @ParameterizedTest(name = "{1}: \"{0}\" = {2}")
    @CsvSource(delimiter = '|', value = {
            "Dec 4, 2026|en-US|2026-12-04",
            "December 18, 2026|en-US|2026-12-18",
            "12/18/2026|en-US|2026-12-18",
            "01/02/2026|en-US|2026-01-02",
            "01/02/2026|en-GB|2026-02-01",
            "18 Dec 2026|en-GB|2026-12-18",
            "18.12.2026|de-DE|2026-12-18",
            "18/12/2026|fr-FR|2026-12-18",
            "2026-12-18|und|2026-12-18",
            "2026-12-18|de-DE|2026-12-18"
    })
    void parsesDatesOnlyWithTheDeclaredLocale(String raw, String tag, String iso) {
        ParsedValue<LocalDate> v = AsOfDateParser.parse(raw, NumberFormatSpec.forTag(tag));
        assertTrue(v.isOk(), v::toString);
        assertEquals(LocalDate.parse(iso), v.value());
    }

    @ParameterizedTest(name = "{1}: \"{0}\" is INVALID")
    @CsvSource(delimiter = '|', value = {
            "Feb 30, 2026|en-US",
            "2026-13-01|und",
            "Dec 18, 2026|und",
            "18.12.2026|en-US",
            "12/18/2026|en-GB",
            "yesterday|en-US"
    })
    void rejectsImpossibleOrForeignDates(String raw, String tag) {
        ParsedValue<LocalDate> v = AsOfDateParser.parse(raw, NumberFormatSpec.forTag(tag));
        assertEquals(ParsedValue.Status.INVALID, v.status(), v::toString);
        assertTrue(v.reason().contains(tag));
    }

    @Test
    void blankDateIsMissing() {
        assertEquals(ParsedValue.Status.MISSING, AsOfDateParser.parse(null, NumberFormatSpec.forTag("en-US")).status());
        assertEquals(ParsedValue.Status.MISSING, AsOfDateParser.parse("  ", NumberFormatSpec.forTag("en-US")).status());
    }

    @Test
    void explicitCurrencyFieldMustAgreeWithTheDisplayedSymbol() {
        ParsedQuote agree = SnapshotParser.parseQuote(TestData.fd("R1", "SYN-ALFA", "$5.00", "USD", "0.10", "2.04"),
                NumberFormatSpec.forTag("und"));
        // "und" has no '$' grammar issue: the symbol is stripped before the canonical number is parsed
        assertEquals("USD", agree.currency().value());

        ParsedQuote conflict = SnapshotParser.parseQuote(TestData.fd("R2", "SYN-ALFA", "\u20AC5.00", "USD", "0.10", "2.04"),
                NumberFormatSpec.forTag("und"));
        assertEquals(ParsedValue.Status.INVALID, conflict.currency().status());
        assertTrue(conflict.currency().reason().contains("price shows EUR but currency field says USD"));

        ParsedQuote notIso = SnapshotParser.parseQuote(TestData.fd("R3", "SYN-ALFA", "5.00", "usd", "0.10", "2.04"),
                NumberFormatSpec.forTag("und"));
        assertEquals(ParsedValue.Status.INVALID, notIso.currency().status());
    }

    @Test
    void directionCues() {
        assertEquals(Direction.UP, Direction.ofCue("up"));
        assertEquals(Direction.FLAT, Direction.ofCue("Unchanged"));
        assertEquals(null, Direction.ofCue(" "));
        ParsedQuote bad = SnapshotParser.parseQuote(TestData.ui("R1", "SYN-ALFA", "$5.00", "+0.10", "+2.04%", "sideways"),
                NumberFormatSpec.forTag("en-US"));
        assertEquals(ParsedValue.Status.INVALID, bad.directionCue().status());
        assertEquals(Direction.DOWN, Direction.ofSign(new BigDecimal("-0.01")));
        assertEquals("flat", Direction.ofSign(BigDecimal.ZERO).wire());
    }
}
