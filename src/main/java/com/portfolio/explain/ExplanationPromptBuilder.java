package com.portfolio.explain;

import com.portfolio.dq.validate.Finding;
import com.portfolio.dq.validate.ValidationReport;

import java.util.Map;

/**
 * Builds the prompt an optional live model would receive. Input is only the computed report and its evidence
 * index: case labels (expected verdict / error codes) are never passed in, so they cannot leak into the prompt.
 * The model's answer would go through {@link ExplanationJson} and {@link ExplanationVerifier} like any replay fixture.
 */
public final class ExplanationPromptBuilder {

    public static final String PROMPT_VERSION = "grounded-explanation-prompt/v2";

    public String build(ValidationReport report, EvidenceIndex index) {
        StringBuilder p = new StringBuilder();
        p.append("Prompt version: ").append(PROMPT_VERSION).append('\n');
        p.append("You explain data-quality findings that a deterministic validator has already computed.\n");
        p.append("Rules:\n");
        p.append("1. Do not change, re-derive or question the verdict. Explain only the findings listed below.\n");
        p.append("2. Write every ticker, date, number and currency exactly as in the evidence rows below (canonical numbers,\n");
        p.append("   ISO dates yyyy-MM-dd, ISO currency codes) and put its marker [ROW_ID.field] right after it, for example\n");
        p.append("   'SYN-AAAA [UI-X-01.symbol] shows +1.50% [UI-X-01.change_percent] on the page'. Each marker must also be\n");
        p.append("   a citation {row_id, field, value} of the same claim, and each citation must be marked in the text.\n");
        p.append("3. Write change values with an explicit sign (+2.20, -2.11). Never round or convert values. No number words,\n");
        p.append("   no dates without a year, no relative dates, no '$' or 'dollars' (write the ISO code).\n");
        p.append("4. Say where a value comes from only if it is true: 'page' for UI rows, 'feed' for feed rows, 'watchlist' for\n");
        p.append("   watchlist rows. Write day counts with 'days', percentages with '%', 'dated' only before an as_of date.\n");
        p.append("5. Do not describe a failing check as fine, current or consistent.\n");
        p.append("6. If any price or the as-of date is missing, set status ABSTAIN, make no claims, state no values or\n");
        p.append("   outcomes, and list the missing {row_id, field} pairs in missing_evidence. Otherwise abstain_reason is null.\n");
        p.append("7. No investment advice, recommendations, price targets, forecasts or trading decisions.\n");
        p.append("8. Cover every ERROR finding with one claim whose 'about' is the finding code and that marks a value of it.\n");
        p.append("Answer with one JSON object, schema ").append(Explanation.SCHEMA_VERSION)
                .append(": schema_version, explanation_id, case_id, status, abstain_reason, summary, claims[{claim_id, about, text,"
                        + " citations[{row_id, field, value}]}], missing_evidence[{row_id, field}], provenance{producer,"
                        + " authored_by, authored_on, model_call, note}. No other fields.\n\n");
        p.append("case_id: ").append(report.caseId()).append('\n');
        p.append("verdict (fixed, for context only): ").append(report.verdict()).append("\n\n");
        p.append("Findings:\n");
        if (report.findings().isEmpty()) {
            p.append("- none (use about = NO_FINDINGS and mark values of the REPORT row)\n");
        }
        for (Finding f : report.findings()) {
            p.append("- ").append(f.findingId()).append(' ').append(f.code()).append(" [").append(f.severity()).append("] ")
                    .append(f.message()).append(" evidence ").append(f.evidenceRowIds()).append('\n');
        }
        p.append("\nEvidence rows (row_id: field=value; <missing> means no value):\n");
        for (EvidenceIndex.Row row : index.rows().values()) {
            p.append("- ").append(row.rowId()).append(" (").append(row.kind()).append("):");
            for (Map.Entry<String, EvidenceValue> e : row.fields().entrySet()) {
                p.append(' ').append(e.getKey()).append('=').append(e.getValue());
            }
            p.append('\n');
        }
        return p.toString();
    }
}
