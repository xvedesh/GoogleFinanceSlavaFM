package com.portfolio.explain;

import com.portfolio.dq.validate.Finding;
import com.portfolio.dq.validate.ValidationReport;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Deterministic baseline explainer: plain sentences built from the report's findings, citing the exact evidence
 * values. No model is involved. It is the reference any model-written explanation is compared with, and it shows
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
        Set<String> tickers = new LinkedHashSet<>();
        int i = 1;
        for (Finding f : report.errors()) {
            Explanation.Claim c = claim("C" + i++, f, index);
            claims.add(c);
            if (f.symbol() != null) {
                tickers.add(f.symbol());
            }
        }
        String summary = "The snapshot failed the data-quality check"
                + (tickers.isEmpty() ? "." : "; affected tickers: " + String.join(", ", tickers) + ".");
        return new Explanation(Explanation.SCHEMA_VERSION, id, report.caseId(), Explanation.Status.EXPLAINED, null,
                summary, claims, List.of(), provenance);
    }

    private static Explanation.Claim passClaim(ValidationReport report, EvidenceIndex index) {
        String meta = report.ui().metaRowId();
        List<Explanation.Citation> cits = new ArrayList<>();
        cits.add(cite(index, EvidenceIndex.REPORT_ROW, "verdict"));
        cits.add(cite(index, EvidenceIndex.REPORT_ROW, "present_count"));
        cits.add(cite(index, EvidenceIndex.REPORT_ROW, "watchlist_count"));
        cits.add(cite(index, meta, "as_of"));
        cits.add(cite(index, EvidenceIndex.REPORT_ROW, "ui_age_days"));
        cits.add(cite(index, report.policy().rowId(), "max_age_days"));
        String text = "All " + value(index, EvidenceIndex.REPORT_ROW, "present_count") + " of "
                + value(index, EvidenceIndex.REPORT_ROW, "watchlist_count") + " watchlist tickers are shown, and the snapshot dated "
                + value(index, meta, "as_of") + " is " + value(index, EvidenceIndex.REPORT_ROW, "ui_age_days")
                + " days old, within the " + value(index, report.policy().rowId(), "max_age_days") + "-day limit.";
        return new Explanation.Claim("C1", Explanation.Claim.NO_FINDINGS, text, cits);
    }

    private static Explanation.Claim claim(String id, Finding f, EvidenceIndex index) {
        List<String> ev = f.evidenceRowIds();
        String first = ev.isEmpty() ? f.findingId() : ev.get(0);
        String second = ev.size() > 1 ? ev.get(1) : null;
        String sym = f.symbol();
        List<Explanation.Citation> c = new ArrayList<>();
        String text;
        switch (f.code()) {
            case STALE_SNAPSHOT:
                c.add(cite(index, first, "as_of"));
                c.add(cite(index, f.findingId(), "age_days"));
                c.add(cite(index, second, "reference_date"));
                c.add(cite(index, second, "max_age_days"));
                text = "The page snapshot is dated " + val(c, 0) + ", " + val(c, 1) + " days before the reference date "
                        + val(c, 2) + "; the limit is " + val(c, 3) + " days.";
                break;
            case FUTURE_AS_OF:
                c.add(cite(index, first, "as_of"));
                c.add(cite(index, second, "reference_date"));
                text = "The page snapshot is dated " + val(c, 0) + ", after the reference date " + val(c, 1) + ".";
                break;
            case AS_OF_MISMATCH:
                c.add(cite(index, first, "as_of"));
                c.add(cite(index, second, "as_of"));
                text = "The page is dated " + val(c, 0) + " but the reference feed is dated " + val(c, 1) + ".";
                break;
            case CURRENCY_MISMATCH:
                c.add(cite(index, first, "symbol"));
                c.add(cite(index, first, "currency"));
                c.add(cite(index, second, "currency"));
                text = "UI_VS_FEED".equals(f.scope())
                        ? sym + " is quoted in " + val(c, 1) + " on the page but in " + val(c, 2) + " in the reference feed."
                        : sym + " is quoted in " + val(c, 1) + ", but the watchlist expects " + val(c, 2) + ".";
                break;
            case SIGN_MISMATCH:
                if ("UI_VS_FEED".equals(f.scope())) {
                    c.add(cite(index, first, "symbol"));
                    c.add(cite(index, first, "change_percent"));
                    c.add(cite(index, second, "change_percent"));
                    text = sym + " shows a change of " + signed(c, 1) + "% on the page, while the reference feed shows "
                            + signed(c, 2) + "%.";
                } else if ("direction".equals(f.field())) {
                    c.add(cite(index, first, "symbol"));
                    c.add(cite(index, first, "direction"));
                    c.add(cite(index, first, "change_percent"));
                    text = sym + " is marked '" + val(c, 1) + "' while its change % is " + signed(c, 2) + "%.";
                } else {
                    c.add(cite(index, first, "symbol"));
                    c.add(cite(index, first, "change"));
                    c.add(cite(index, first, "change_percent"));
                    text = sym + " shows a change of " + signed(c, 1) + " but a change % of " + signed(c, 2) + "%.";
                }
                break;
            case PRICE_MISMATCH:
                c.add(cite(index, first, "symbol"));
                c.add(cite(index, first, "price"));
                c.add(cite(index, second, "price"));
                c.add(cite(index, f.findingId(), "abs_difference"));
                text = sym + " is priced at " + val(c, 1) + " on the page and " + val(c, 2)
                        + " in the reference feed, a difference of " + val(c, 3) + ".";
                break;
            case INCONSISTENT_CHANGE:
                c.add(cite(index, first, "symbol"));
                c.add(cite(index, first, "change_percent"));
                c.add(cite(index, f.findingId(), "computed_change_percent"));
                text = sym + " shows a change % of " + signed(c, 1) + "%, but its change and price imply "
                        + signed(c, 2) + "%.";
                break;
            case DUPLICATE_TICKER:
                for (String row : ev) {
                    c.add(cite(index, row, "symbol"));
                }
                c.add(cite(index, f.findingId(), "row_count"));
                text = sym + " appears in " + val(c, c.size() - 1) + " rows of the " + f.scope().toLowerCase(Locale.ROOT) + ".";
                break;
            case MISSING_EXPECTED_TICKER:
                c.add(cite(index, first, "symbol"));
                text = sym + " is in the watchlist but not shown on the page.";
                break;
            case NON_POSITIVE_PRICE:
                c.add(cite(index, first, "symbol"));
                c.add(cite(index, first, "price"));
                text = sym + " shows a price of " + signed(c, 1) + ", which is not positive.";
                break;
            default:
                c.add(cite(index, f.findingId(), "code"));
                if (sym != null) {
                    c.add(cite(index, first, "symbol"));
                }
                text = "The validator reported " + f.code().name().toLowerCase(Locale.ROOT).replace('_', ' ')
                        + (sym == null ? "" : " for " + sym) + ".";
                break;
        }
        return new Explanation.Claim(id, f.code().name(), text, c);
    }

    private static Explanation.Citation cite(EvidenceIndex index, String rowId, String field) {
        EvidenceIndex.Row row = index.row(rowId);
        EvidenceValue v = row == null ? null : row.field(field);
        if (v == null) {
            throw new IllegalStateException("template needs " + rowId + "." + field + ", which the evidence does not have");
        }
        return new Explanation.Citation(rowId, field, v.canonical());
    }

    private static String value(EvidenceIndex index, String rowId, String field) {
        return index.row(rowId).field(field).canonical();
    }

    private static String val(List<Explanation.Citation> c, int i) {
        return c.get(i).value();
    }

    private static String signed(List<Explanation.Citation> c, int i) {
        BigDecimal v = new BigDecimal(c.get(i).value());
        return v.signum() > 0 ? "+" + v.toPlainString() : v.toPlainString();
    }
}
