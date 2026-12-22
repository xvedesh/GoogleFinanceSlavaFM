package com.portfolio.explain;

import com.portfolio.dq.validate.Finding;
import com.portfolio.dq.validate.ValidationReport;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Deterministic baseline explainer: plain sentences built from the report's findings, each value followed by its
 * evidence marker ({@code [ROW.field]}) and cited with the exact evidence value. No model is involved. It is the reference any model-written explanation is compared with, and it shows
 * that a correct explanation passes the same verifier that rejects the sentinels.
 */
public final class TemplateExplainer {

    public static final String PRODUCER = "com.portfolio.explain.TemplateExplainer";

    public Explanation explain(ValidationReport report) {
        EvidenceIndex index = EvidenceIndex.from(report);
        Explanation.Provenance provenance = new Explanation.Provenance(PRODUCER, "deterministic template (no model)",
                report.policy().referenceDate().toString(), false,
                "Generated from the validator's findings; values copied from the evidence index.");
        String id = report.caseId() + "-template";
        List<Explanation.FieldRef> missing = ExplanationVerifier.requiredMissing(report);
        if (!missing.isEmpty()) {
            return new Explanation(Explanation.SCHEMA_VERSION, id, report.caseId(), Explanation.Status.ABSTAIN,
                    "A price or the as-of date is missing, so no values can be explained.",
                    "Explanation withheld: required price or date evidence is missing.", List.of(), missing, provenance);
        }
        List<Explanation.Claim> claims = new ArrayList<>();
        if (report.errors().isEmpty()) {
            claims.add(passClaim(report, index));
            return new Explanation(Explanation.SCHEMA_VERSION, id, report.caseId(), Explanation.Status.EXPLAINED, null,
                    "The snapshot passed every data-quality check.", claims, List.of(), provenance);
        }
        Map<String, String> tickers = new LinkedHashMap<>();
        int i = 1;
        for (Finding f : report.errors()) {
            Explanation.Claim c = claim("C" + i++, f, index);
            claims.add(c);
            if (f.symbol() != null) {
                tickers.putIfAbsent(f.symbol(), f.symbol() + " [" + f.findingId() + ".symbol]");
            }
        }
        String summary = "The snapshot failed the data-quality check"
                + (tickers.isEmpty() ? "." : "; affected tickers: " + String.join(", ", tickers.values()) + ".");
        return new Explanation(Explanation.SCHEMA_VERSION, id, report.caseId(), Explanation.Status.EXPLAINED, null,
                summary, claims, List.of(), provenance);
    }

    private static Explanation.Claim passClaim(ValidationReport report, EvidenceIndex index) {
        String meta = report.ui().metaRowId();
        String policy = report.policy().rowId();
        Texts t = new Texts(index);
        String text = "All " + t.v(EvidenceIndex.REPORT_ROW, "present_count") + " of " + t.v(EvidenceIndex.REPORT_ROW, "watchlist_count")
                + " watchlist tickers are shown, and the snapshot dated " + t.v(meta, "as_of") + " is "
                + t.v(EvidenceIndex.REPORT_ROW, "ui_age_days") + " days old, within the " + t.v(policy, "max_age_days") + "-day limit.";
        return new Explanation.Claim("C1", Explanation.Claim.NO_FINDINGS, text, t.citations);
    }

    private static Explanation.Claim claim(String id, Finding f, EvidenceIndex index) {
        List<String> ev = f.evidenceRowIds();
        String first = ev.isEmpty() ? f.findingId() : ev.get(0);
        String second = ev.size() > 1 ? ev.get(1) : null;
        String fid = f.findingId();
        Texts t = new Texts(index);
        String text;
        switch (f.code()) {
            case STALE_SNAPSHOT:
                text = "The page snapshot is dated " + t.v(first, "as_of") + ", " + t.v(fid, "age_days") + " days before the reference date "
                        + t.v(second, "reference_date") + "; the limit is " + t.v(second, "max_age_days") + " days.";
                break;
            case FUTURE_AS_OF:
                text = "The page snapshot is dated " + t.v(first, "as_of") + ", after the reference date " + t.v(second, "reference_date") + ".";
                break;
            case AS_OF_MISMATCH:
                text = "The page is dated " + t.v(first, "as_of") + " but the reference feed is dated " + t.v(second, "as_of") + ".";
                break;
            case CURRENCY_MISMATCH:
                text = "UI_VS_FEED".equals(f.scope())
                        ? t.v(first, "symbol") + " is quoted in " + t.v(first, "currency") + " on the page but in " + t.v(second, "currency")
                        + " in the reference feed."
                        : t.v(first, "symbol") + " is quoted in " + t.v(first, "currency") + " on the page, but the watchlist expects "
                        + t.v(second, "currency") + ".";
                break;
            case SIGN_MISMATCH:
                if ("UI_VS_FEED".equals(f.scope())) {
                    text = t.v(first, "symbol") + " shows a change of " + t.signed(first, "change_percent") + " on the page, while the"
                            + " reference feed shows " + t.signed(second, "change_percent") + ".";
                } else if ("direction".equals(f.field())) {
                    text = t.v(first, "symbol") + " is marked " + t.quoted(first, "direction") + " while its change % is "
                            + t.signed(first, "change_percent") + ".";
                } else {
                    text = t.v(first, "symbol") + " shows a change of " + t.signed(first, "change") + " but a change % of "
                            + t.signed(first, "change_percent") + ".";
                }
                break;
            case CHANGE_MISMATCH:
                String fld = "change".equals(f.field()) ? "change" : "change_percent";
                text = t.v(first, "symbol") + " shows a " + ("change".equals(fld) ? "change" : "change %") + " of " + t.signed(first, fld)
                        + " on the page and " + t.signed(second, fld) + " in the reference feed, a difference of "
                        + t.v(fid, "abs_difference") + ("change".equals(fld) ? "." : " percentage points.");
                break;
            case PRICE_MISMATCH:
                text = t.v(first, "symbol") + " is priced at " + t.v(first, "price") + " on the page and " + t.v(second, "price")
                        + " in the reference feed, a difference of " + t.v(fid, "abs_difference") + ".";
                break;
            case INCONSISTENT_CHANGE:
                if (index.row(fid).field("computed_change_percent") != null) {
                    text = t.v(first, "symbol") + " shows a change % of " + t.signed(first, "change_percent")
                            + ", but its change and price imply " + t.signed(fid, "computed_change_percent") + ".";
                } else {
                    text = t.v(first, "symbol") + " shows a price of " + t.v(first, "price") + " and a change of " + t.signed(first, "change")
                            + ", which imply a previous close of " + t.v(fid, "implied_previous_close") + ".";
                }
                break;
            case DUPLICATE_TICKER:
                text = t.v(first, "symbol") + " appears in " + t.v(fid, "row_count") + " rows of the "
                        + f.scope().toLowerCase(Locale.ROOT).replace('_', ' ') + ".";
                break;
            case MISSING_EXPECTED_TICKER:
                text = t.v(first, "symbol") + " is in the watchlist but not shown on the page.";
                break;
            case NON_POSITIVE_PRICE:
                text = t.v(first, "symbol") + " shows a price of " + t.v(first, "price") + ", which is not positive.";
                break;
            default:
                text = "The validator reported " + t.quoted(fid, "code")
                        + (f.symbol() == null ? "" : " for " + t.v(fid, "symbol")) + ".";
                break;
        }
        return new Explanation.Claim(id, f.code().name(), text, t.citations);
    }

    /** Builds marked text and the matching citations together, so they cannot disagree. */
    private static final class Texts {
        private final EvidenceIndex index;
        private final List<Explanation.Citation> citations = new ArrayList<>();

        Texts(EvidenceIndex index) {
            this.index = index;
        }

        /** The canonical value followed by its marker. */
        String v(String rowId, String field) {
            Explanation.Citation c = cite(index, rowId, field);
            if (!citations.contains(c)) {
                citations.add(c);
            }
            return c.value() + marker(rowId, field);
        }

        /** A change value with an explicit sign, then its marker (percent fields get a % sign). */
        String signed(String rowId, String field) {
            Explanation.Citation c = cite(index, rowId, field);
            if (!citations.contains(c)) {
                citations.add(c);
            }
            BigDecimal v = new BigDecimal(c.value());
            return (v.signum() > 0 ? "+" + v.toPlainString() : v.toPlainString()) + (field.contains("percent") ? "%" : "")
                    + marker(rowId, field);
        }

        /** A text value in single quotes, then its marker. */
        String quoted(String rowId, String field) {
            Explanation.Citation c = cite(index, rowId, field);
            if (!citations.contains(c)) {
                citations.add(c);
            }
            return "'" + c.value() + "'" + marker(rowId, field);
        }

        private static String marker(String rowId, String field) {
            return " [" + rowId + "." + field + "]";
        }
    }

    private static Explanation.Citation cite(EvidenceIndex index, String rowId, String field) {
        EvidenceIndex.Row row = index.row(rowId);
        EvidenceValue v = row == null ? null : row.field(field);
        if (v == null) {
            throw new IllegalStateException("template needs " + rowId + "." + field + ", which the evidence does not have");
        }
        return new Explanation.Citation(rowId, field, v.canonical());
    }
}
