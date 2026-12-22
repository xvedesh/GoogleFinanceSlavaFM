package com.portfolio.dq.parse;

import com.portfolio.dq.model.ParsedValue;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Splits a displayed price such as "$1,234.50", "1.234,50 €" or "CA$12.00" into amount and ISO currency.
 *
 * <p>Convention (documented, not guessed per row): a bare "$" means USD, because other dollar currencies are
 * displayed with a prefix (CA$, A$, HK$). A bare "¥" means JPY; CNY is displayed as "CN¥".
 */
public final class MoneyParser {

    /** Longest tokens first so "CA$" wins over "$". */
    private static final Map<String, String> TOKENS = new LinkedHashMap<>();

    static {
        TOKENS.put("US$", "USD");
        TOKENS.put("CA$", "CAD");
        TOKENS.put("HK$", "HKD");
        TOKENS.put("CN\u00A5", "CNY");
        TOKENS.put("A$", "AUD");
        for (String iso : new String[]{"USD", "EUR", "GBP", "JPY", "CHF", "CAD", "AUD", "CNY", "HKD"}) {
            TOKENS.put(iso, iso);
        }
        TOKENS.put("$", "USD");
        TOKENS.put("\u20AC", "EUR");
        TOKENS.put("\u00A3", "GBP");
        TOKENS.put("\u00A5", "JPY");
    }

    private MoneyParser() {
    }

    /** Parsed amount plus the currency shown next to it (MISSING when no currency token is displayed). */
    public static final class Money {
        private final ParsedValue<BigDecimal> amount;
        private final ParsedValue<String> currency;

        Money(ParsedValue<BigDecimal> amount, ParsedValue<String> currency) {
            this.amount = amount;
            this.currency = currency;
        }

        public ParsedValue<BigDecimal> amount() { return amount; }
        public ParsedValue<String> currency() { return currency; }
    }

    public static Money parse(String raw, NumberFormatSpec spec) {
        if (LocaleNumberParser.isPlaceholder(raw)) {
            return new Money(ParsedValue.missing(raw), ParsedValue.missing(raw));
        }
        String s = raw.strip();
        String sign = "";
        if (s.startsWith("+") || (!s.isEmpty() && (s.charAt(0) == '-' || LocaleNumberParser.MINUS_VARIANTS.indexOf(s.charAt(0)) >= 0))) {
            sign = s.substring(0, 1);
            s = s.substring(1);
        }
        String currency = null;
        for (Map.Entry<String, String> t : TOKENS.entrySet()) {
            if (s.startsWith(t.getKey())) {
                currency = t.getValue();
                s = LocaleNumberParser.stripLeadingSpaces(s.substring(t.getKey().length()));
                break;
            }
        }
        for (Map.Entry<String, String> t : TOKENS.entrySet()) {
            if (s.endsWith(t.getKey())) {
                if (currency != null) {
                    return new Money(ParsedValue.invalid(raw, "currency shown twice"),
                            ParsedValue.invalid(raw, "currency shown twice"));
                }
                currency = t.getValue();
                s = LocaleNumberParser.stripTrailingSpaces(s.substring(0, s.length() - t.getKey().length()));
                break;
            }
        }
        ParsedValue<BigDecimal> amount = LocaleNumberParser.parseDecimal(sign + s, spec);
        if (amount.status() == ParsedValue.Status.MISSING) {
            amount = ParsedValue.invalid(raw, "no digits");
        } else if (amount.isOk()) {
            amount = ParsedValue.ok(amount.value(), raw);
        } else {
            amount = ParsedValue.invalid(raw, amount.reason());
        }
        ParsedValue<String> cur = currency == null ? ParsedValue.missing(raw) : ParsedValue.ok(currency, raw);
        return new Money(amount, cur);
    }
}
