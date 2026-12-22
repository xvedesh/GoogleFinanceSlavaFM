package com.portfolio.explain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * One typed evidence value. {@code canonical == null} means the evidence is missing (e.g. a price shown as "—").
 * Citations are compared by type: numbers by value including sign (2.2 == 2.20, +2.11 != -2.11), dates as ISO dates,
 * currencies as exact ISO-4217 codes, symbols case-insensitively, text exactly.
 */
public final class EvidenceValue {

    public enum Kind { DECIMAL, INTEGER, DATE, CURRENCY, SYMBOL, TEXT }

    static final Pattern CANONICAL_NUMBER = Pattern.compile("[+-]?\\d+(\\.\\d+)?");

    private final Kind kind;
    private final String canonical;

    private EvidenceValue(Kind kind, String canonical) {
        this.kind = Objects.requireNonNull(kind, "kind");
        this.canonical = canonical;
    }

    public static EvidenceValue decimal(BigDecimal v) {
        return new EvidenceValue(Kind.DECIMAL, v == null ? null : v.toPlainString());
    }

    public static EvidenceValue integer(Long v) {
        return new EvidenceValue(Kind.INTEGER, v == null ? null : Long.toString(v));
    }

    public static EvidenceValue date(LocalDate v) {
        return new EvidenceValue(Kind.DATE, v == null ? null : v.toString());
    }

    public static EvidenceValue currency(String v) {
        return new EvidenceValue(Kind.CURRENCY, v);
    }

    public static EvidenceValue symbol(String v) {
        return new EvidenceValue(Kind.SYMBOL, v == null || v.isBlank() ? null : v.strip());
    }

    public static EvidenceValue text(String v) {
        return new EvidenceValue(Kind.TEXT, v);
    }

    /** Types a validator fact by its key (facts are already canonical strings). */
    static EvidenceValue fact(String key, String v) {
        if (v == null) {
            return text(null);
        }
        if (key.endsWith("_currency")) {
            return currency(v);
        }
        if ("as_of".equals(key) || key.endsWith("_date")) {
            return date(LocalDate.parse(v));
        }
        if (key.endsWith("_days") || "row_count".equals(key)) {
            return integer(Long.parseLong(v));
        }
        if (CANONICAL_NUMBER.matcher(v).matches()) {
            return decimal(new BigDecimal(v));
        }
        return text(v);
    }

    public Kind kind() {
        return kind;
    }

    /** Canonical form, or null when the evidence is missing. */
    public String canonical() {
        return canonical;
    }

    public boolean isMissing() {
        return canonical == null;
    }

    public boolean isNumeric() {
        return kind == Kind.DECIMAL || kind == Kind.INTEGER;
    }

    public BigDecimal number() {
        return isNumeric() && canonical != null ? new BigDecimal(canonical) : null;
    }

    /**
     * Compares a cited value with this evidence.
     *
     * @return null when the citation is exact, otherwise the reason it is not
     */
    public String mismatch(String cited) {
        if (canonical == null) {
            return cited == null ? null : "evidence has no value (missing), cited " + cited;
        }
        if (cited == null) {
            return "cited no value, evidence " + canonical;
        }
        switch (kind) {
            case DECIMAL:
            case INTEGER:
                if (!CANONICAL_NUMBER.matcher(cited.strip()).matches()) {
                    return "cited '" + cited + "' is not a canonical number, evidence " + canonical;
                }
                return new BigDecimal(cited.strip()).compareTo(new BigDecimal(canonical)) == 0 ? null
                        : "cited " + cited + ", evidence " + canonical;
            case DATE:
                try {
                    return LocalDate.parse(cited.strip()).toString().equals(canonical) ? null
                            : "cited " + cited + ", evidence " + canonical;
                } catch (DateTimeParseException e) {
                    return "cited '" + cited + "' is not an ISO date, evidence " + canonical;
                }
            case SYMBOL:
                return cited.strip().toUpperCase(Locale.ROOT).equals(canonical.toUpperCase(Locale.ROOT)) ? null
                        : "cited " + cited + ", evidence " + canonical;
            case CURRENCY:
            case TEXT:
            default:
                return cited.equals(canonical) ? null : "cited " + cited + ", evidence " + canonical;
        }
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof EvidenceValue)) {
            return false;
        }
        EvidenceValue other = (EvidenceValue) o;
        return kind == other.kind && Objects.equals(canonical, other.canonical);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, canonical);
    }

    @Override
    public String toString() {
        return canonical == null ? "<missing>" : canonical;
    }
}
