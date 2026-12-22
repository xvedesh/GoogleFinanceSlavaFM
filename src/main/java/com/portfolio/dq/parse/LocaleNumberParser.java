package com.portfolio.dq.parse;

import com.portfolio.dq.model.ParsedValue;

import java.math.BigDecimal;
import java.util.Set;

/**
 * Strict, locale-declared decimal parser. Unlike {@link java.text.DecimalFormat} it never stops at the first
 * unexpected character and never accepts misplaced grouping ("1,23.4"), so "parsed" always means "fully parsed".
 *
 * <p>Supported sign forms: leading '+', leading '-', a leading dash variant used as a minus sign (U+2010..U+2015,
 * U+2212, U+FE63, U+FF0D; see {@link #MINUS_VARIANTS}), accounting parentheses "(12.30)". A dash on its own is a
 * placeholder (missing value), not a sign.
 */
public final class LocaleNumberParser {

    private static final Set<String> PLACEHOLDERS = Set.of("", "-", "\u2013", "\u2014", "n/a", "na", "--");

    /**
     * Characters read as a minus sign when they directly precede a number: hyphen, non-breaking hyphen, figure dash,
     * en dash, em dash, horizontal bar (U+2010..U+2015), minus sign (U+2212), small and full-width hyphen-minus
     * (U+FE63, U+FF0D). The explanation verifier uses the same set, so text and data read signs the same way.
     */
    public static final String MINUS_VARIANTS = "\u2010\u2011\u2012\u2013\u2014\u2015\u2212\uFE63\uFF0D";

    /** Replaces every minus variant with '-'. */
    public static String normalizeMinus(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            b.append(MINUS_VARIANTS.indexOf(c) >= 0 ? '-' : c);
        }
        return b.toString();
    }

    private LocaleNumberParser() {
    }

    /** True for null, blank and the dash/"N/A" placeholders sources show instead of a value. */
    public static boolean isPlaceholder(String raw) {
        return raw == null || PLACEHOLDERS.contains(raw.strip().toLowerCase(java.util.Locale.ROOT));
    }

    public static ParsedValue<BigDecimal> parseDecimal(String raw, NumberFormatSpec spec) {
        if (isPlaceholder(raw)) {
            return ParsedValue.missing(raw);
        }
        String s = normalizeMinus(raw.strip());
        boolean negative = false;
        boolean accounting = false;
        if (s.startsWith("(") && s.endsWith(")")) {
            accounting = true;
            negative = true;
            s = s.substring(1, s.length() - 1);
        }
        if (s.startsWith("+") || s.startsWith("-")) {
            if (accounting) {
                return ParsedValue.invalid(raw, "sign inside accounting parentheses");
            }
            negative = s.charAt(0) == '-';
            s = s.substring(1);
        }
        if (s.isEmpty()) {
            return ParsedValue.invalid(raw, "no digits");
        }
        char dec = spec.decimalSeparator();
        int d = s.indexOf(dec);
        if (d >= 0 && d != s.lastIndexOf(dec)) {
            return ParsedValue.invalid(raw, "more than one decimal separator '" + dec + "' for " + spec.tag());
        }
        String intPart = d < 0 ? s : s.substring(0, d);
        String frac = d < 0 ? "" : s.substring(d + 1);
        if (d >= 0 && frac.isEmpty()) {
            return ParsedValue.invalid(raw, "decimal separator without fraction digits");
        }
        if (!allAsciiDigits(frac)) {
            return ParsedValue.invalid(raw, "unexpected character in fraction digits for " + spec.tag());
        }
        if (intPart.isEmpty()) {
            return ParsedValue.invalid(raw, "missing integer digits");
        }
        String digits = intPart;
        if (!allAsciiDigits(intPart)) {
            String grouped = checkGrouping(intPart, spec);
            if (grouped == null) {
                return ParsedValue.invalid(raw, "invalid digits or grouping for " + spec.tag());
            }
            digits = grouped;
        }
        BigDecimal value = new BigDecimal(frac.isEmpty() ? digits : digits + "." + frac);
        return ParsedValue.ok(negative ? value.negate() : value, raw);
    }

    /** Parses a percentage; UI values must show '%', canonical feed values are plain numbers. */
    public static ParsedValue<BigDecimal> parsePercent(String raw, NumberFormatSpec spec) {
        if (isPlaceholder(raw)) {
            return ParsedValue.missing(raw);
        }
        String s = raw.strip();
        if (s.endsWith("%")) {
            s = stripTrailingSpaces(s.substring(0, s.length() - 1));
        } else if (!spec.isCanonical()) {
            return ParsedValue.invalid(raw, "percent sign missing");
        }
        ParsedValue<BigDecimal> v = parseDecimal(s, spec);
        if (v.isOk()) {
            return ParsedValue.ok(v.value(), raw);
        }
        return v.status() == ParsedValue.Status.MISSING ? ParsedValue.invalid(raw, "no digits") : ParsedValue.invalid(raw, v.reason());
    }

    static String stripTrailingSpaces(String s) {
        int end = s.length();
        while (end > 0 && isSpace(s.charAt(end - 1))) {
            end--;
        }
        return s.substring(0, end);
    }

    static String stripLeadingSpaces(String s) {
        int start = 0;
        while (start < s.length() && isSpace(s.charAt(start))) {
            start++;
        }
        return s.substring(start);
    }

    static boolean isSpace(char c) {
        return Character.isWhitespace(c) || c == '\u00A0' || c == '\u202F' || c == '\u2009';
    }

    /** Returns the digits without grouping if the grouping is well-formed (one separator kind, groups of 3). */
    private static String checkGrouping(String intPart, NumberFormatSpec spec) {
        Character sep = null;
        StringBuilder digits = new StringBuilder();
        int groupLen = 0;
        boolean firstGroup = true;
        for (int i = 0; i < intPart.length(); i++) {
            char c = intPart.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
                groupLen++;
                continue;
            }
            if (!spec.isGroupingSeparator(c) || (sep != null && sep != c)) {
                return null;
            }
            sep = c;
            if (firstGroup ? (groupLen < 1 || groupLen > 3) : groupLen != 3) {
                return null;
            }
            firstGroup = false;
            groupLen = 0;
        }
        if (sep == null || groupLen != 3) {
            return null;
        }
        return digits.toString();
    }

    private static boolean allAsciiDigits(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }
}
