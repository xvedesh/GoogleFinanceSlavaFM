package com.portfolio.dq.parse;

import com.portfolio.dq.model.ParsedValue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocaleNumberParserTest {

    private static BigDecimal ok(String raw, String tag) {
        ParsedValue<BigDecimal> v = LocaleNumberParser.parseDecimal(raw, NumberFormatSpec.forTag(tag));
        assertTrue(v.isOk(), () -> "expected OK for '" + raw + "' in " + tag + " but was " + v);
        return v.value();
    }

    @ParameterizedTest(name = "{1}: \"{0}\" = {2}")
    @CsvSource(delimiter = '|', quoteCharacter = '"', value = {
            "1,234.50|en-US|1234.50",
            "1,234,567.89|en-US|1234567.89",
            "12.30|en-US|12.30",
            "+12.30|en-US|12.30",
            "-0.65|en-US|-0.65",
            "(6.82)|en-US|-6.82",
            "\u22122.15|en-US|-2.15",
            "0.00|en-US|0.00",
            "1,234|en-US|1234",
            "1.234,50|de-DE|1234.50",
            "\u22126,82|de-DE|-6.82",
            "1,234|de-DE|1.234",
            "1 234,50|fr-FR|1234.50",
            "1\u00A0234,50|fr-FR|1234.50",
            "1\u202F234,50|fr-FR|1234.50",
            "1'234.50|de-CH|1234.50",
            "1\u2019234.50|de-CH|1234.50",
            "1234.50|und|1234.50",
            "-2.11|und|-2.11",
            "1,234.50|en-GB|1234.50",
            "12.30|en|12.30"
    })
    void parsesDeclaredLocaleFormats(String raw, String tag, String expected) {
        BigDecimal v = ok(raw, tag);
        assertEquals(0, new BigDecimal(expected).compareTo(v), () -> raw + " parsed to " + v);
    }

    @Test
    void keepsScaleAndSignExactly() {
        assertEquals("-6.82", ok("(6.82)", "en-US").toPlainString());
        assertEquals("1234.50", ok("1,234.50", "en-US").toPlainString());
        assertEquals(0, ok("-0.00", "en-US").signum(), "negative zero is zero");
    }

    @ParameterizedTest(name = "{1}: \"{0}\" is INVALID")
    @CsvSource(delimiter = '|', value = {
            "1,23.4|en-US",
            "1.234,50|en-US",
            "1,234.50|de-DE",
            "12.|en-US",
            ".5|en-US",
            "1,2345|en-US",
            "1234,567|en-US",
            "12a|en-US",
            "--5|en-US",
            "(+5)|en-US",
            "1,234,5|en-US",
            "1 234.50|en-US",
            "1,234.50|und",
            "+ 5|en-US",
            "1.2.3|en-US",
            "\u0661\u0662|en-US",
            "1 234.5|fr-FR"
    })
    void rejectsMalformedOrWrongLocaleNumbers(String raw, String tag) {
        ParsedValue<BigDecimal> v = LocaleNumberParser.parseDecimal(raw, NumberFormatSpec.forTag(tag));
        assertEquals(ParsedValue.Status.INVALID, v.status(), () -> raw + " in " + tag + " should be INVALID, was " + v);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "-", "\u2014", "\u2013", "N/A", "n/a", "--"})
    void placeholdersAreMissingNotZero(String raw) {
        assertEquals(ParsedValue.Status.MISSING,
                LocaleNumberParser.parseDecimal(raw, NumberFormatSpec.forTag("en-US")).status());
    }

    @ParameterizedTest(name = "{1}: \"{0}\" = {2}%")
    @CsvSource(delimiter = '|', value = {
            "+1.01%|en-US|1.01",
            "-0.74%|en-US|-0.74",
            "0.00%|en-US|0.00",
            "+1,01\u00A0%|de-DE|1.01",
            "\u22122,15 %|de-DE|-2.15",
            "1.01|und|1.01"
    })
    void parsesPercent(String raw, String tag, String expected) {
        ParsedValue<BigDecimal> v = LocaleNumberParser.parsePercent(raw, NumberFormatSpec.forTag(tag));
        assertTrue(v.isOk(), v::toString);
        assertEquals(0, new BigDecimal(expected).compareTo(v.value()));
    }

    @Test
    void percentRequiresSignOnDisplayedValues() {
        assertEquals("percent sign missing",
                LocaleNumberParser.parsePercent("1.01", NumberFormatSpec.forTag("en-US")).reason());
        assertEquals(ParsedValue.Status.INVALID,
                LocaleNumberParser.parsePercent("%", NumberFormatSpec.forTag("en-US")).status());
        assertEquals(ParsedValue.Status.INVALID,
                LocaleNumberParser.parsePercent("1,01%", NumberFormatSpec.forTag("en-US")).status());
        assertEquals(ParsedValue.Status.MISSING,
                LocaleNumberParser.parsePercent("\u2014", NumberFormatSpec.forTag("en-US")).status());
    }

    @Test
    void unsupportedLocaleFailsLoudly() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> NumberFormatSpec.forTag("xx-YY"));
        assertTrue(e.getMessage().contains("Unsupported locale tag 'xx-YY'"));
        assertTrue(NumberFormatSpec.supportedTags().contains("de-DE"));
        assertTrue(NumberFormatSpec.forTag("und").isCanonical());
        assertEquals("en-US", NumberFormatSpec.forTag("en").toString());
    }
}
