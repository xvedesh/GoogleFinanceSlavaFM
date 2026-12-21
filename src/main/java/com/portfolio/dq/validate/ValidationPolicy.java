package com.portfolio.dq.validate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Thresholds for one validation run. The reference date is an explicit input (never the system clock) so the
 * same fixtures give the same verdict on any day.
 */
public final class ValidationPolicy {

    public static final String DEFAULT_ROW_ID = "POLICY";

    private final String rowId;
    private final LocalDate referenceDate;
    private final int maxAgeDays;
    private final BigDecimal priceTolerance;
    private final BigDecimal percentTolerance;
    private final boolean requireAllExpected;

    public ValidationPolicy(String rowId, LocalDate referenceDate, int maxAgeDays, BigDecimal priceTolerance,
                            BigDecimal percentTolerance, boolean requireAllExpected) {
        this.rowId = Objects.requireNonNull(rowId, "rowId");
        this.referenceDate = Objects.requireNonNull(referenceDate, "referenceDate");
        if (maxAgeDays < 0) {
            throw new IllegalArgumentException("maxAgeDays must be >= 0");
        }
        this.maxAgeDays = maxAgeDays;
        this.priceTolerance = requireNonNegative(priceTolerance, "priceTolerance");
        this.percentTolerance = requireNonNegative(percentTolerance, "percentTolerance");
        this.requireAllExpected = requireAllExpected;
    }

    public static ValidationPolicy of(LocalDate referenceDate, int maxAgeDays) {
        return new ValidationPolicy(DEFAULT_ROW_ID, referenceDate, maxAgeDays, new BigDecimal("0.01"),
                new BigDecimal("0.05"), true);
    }

    private static BigDecimal requireNonNegative(BigDecimal v, String name) {
        Objects.requireNonNull(v, name);
        if (v.signum() < 0) {
            throw new IllegalArgumentException(name + " must be >= 0");
        }
        return v;
    }

    public String rowId() { return rowId; }
    public LocalDate referenceDate() { return referenceDate; }
    public int maxAgeDays() { return maxAgeDays; }
    public BigDecimal priceTolerance() { return priceTolerance; }
    public BigDecimal percentTolerance() { return percentTolerance; }
    public boolean requireAllExpected() { return requireAllExpected; }

    /** Citable policy facts in canonical form. */
    public Map<String, String> fields() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("reference_date", referenceDate.toString());
        m.put("max_age_days", Integer.toString(maxAgeDays));
        m.put("price_tolerance", priceTolerance.toPlainString());
        m.put("percent_tolerance", percentTolerance.toPlainString());
        m.put("require_all_expected", Boolean.toString(requireAllExpected));
        return m;
    }
}
