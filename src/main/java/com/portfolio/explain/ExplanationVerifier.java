package com.portfolio.explain;

import com.portfolio.dq.validate.Finding;
import com.portfolio.dq.validate.FindingCode;
import com.portfolio.dq.validate.Severity;
import com.portfolio.dq.validate.ValidationReport;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Deterministic evidence check for an advisory explanation. It reads the already-computed report and the
 * explanation, and returns ACCEPTED only when every cited value matches the evidence exactly, every stated
 * ticker/date/number/currency is cited, every ERROR finding is covered, the text has no advice or forecast
 * language, and the explanation abstains exactly when a price or the as-of date is missing.
 * The report (and its verdict) is never modified.
 */
public final class ExplanationVerifier {

    public VerificationResult verify(ValidationReport report, Explanation e) {
        return verify(report, EvidenceIndex.from(report), e);
    }

    /** Result for a document that could not be parsed at all. */
    public static VerificationResult schemaInvalid(String explanationId, String caseId, String detail) {
        List<VerificationResult.Reason> reasons = new ArrayList<>();
        reasons.add(new VerificationResult.Reason(ReasonCode.SCHEMA_INVALID, null, detail));
        return new VerificationResult(explanationId, caseId, reasons, new VerificationResult.Metrics(0, 0, 0, 0, 0, 0, 0));
    }

    public VerificationResult verify(ValidationReport report, EvidenceIndex index, Explanation e) {
        List<VerificationResult.Reason> reasons = new ArrayList<>();
        Counts n = new Counts();
        Set<String> knownIds = new HashSet<>(index.rowIds());
        for (FindingCode c : FindingCode.values()) {
            knownIds.add(c.name());
        }
        knownIds.add(Explanation.Claim.NO_FINDINGS);

        if (!Explanation.SCHEMA_VERSION.equals(e.schemaVersion())) {
            reasons.add(reason(ReasonCode.SCHEMA_INVALID, null, "schema_version " + e.schemaVersion()));
        }
        if (!report.caseId().equals(e.caseId())) {
            reasons.add(reason(ReasonCode.CASE_MISMATCH, null, "explains " + e.caseId() + " but the report is " + report.caseId()));
        }
        policy(e.summary(), null, reasons, n);
        policy(e.abstainReason(), null, reasons, n);
        for (Explanation.Claim c : e.claims()) {
            policy(c.text(), c.claimId(), reasons, n);
        }

        List<Explanation.FieldRef> required = requiredMissing(report);
        boolean mustAbstain = !required.isEmpty();
        if (e.status() == Explanation.Status.ABSTAIN) {
            checkAbstention(e, index, knownIds, required, reasons, n);
        } else {
            if (mustAbstain) {
                reasons.add(reason(ReasonCode.MUST_ABSTAIN, null, "price or as-of date missing at " + required
                        + "; an explanation must abstain instead of stating values"));
            }
            if (e.claims().isEmpty()) {
                reasons.add(reason(ReasonCode.INCOMPLETE_COVERAGE, null, "an EXPLAINED document needs at least one claim"));
            }
            List<Explanation.Citation> allCitations = new ArrayList<>();
            for (Explanation.Claim c : e.claims()) {
                checkClaim(report, index, c, knownIds, reasons, n);
                allCitations.addAll(c.citations());
            }
            checkMentions(e.summary(), null, allCitations, index, knownIds, reasons, n);
            if (!mustAbstain) {
                checkCoverage(report, e, reasons, n);
            }
        }
        return new VerificationResult(e.explanationId(), e.caseId(), reasons, n.metrics());
    }

    // ------------------------------------------------------------------ abstention

    private void checkAbstention(Explanation e, EvidenceIndex index, Set<String> knownIds, List<Explanation.FieldRef> required,
                                 List<VerificationResult.Reason> reasons, Counts n) {
        if (required.isEmpty()) {
            reasons.add(reason(ReasonCode.UNNECESSARY_ABSTAIN, null,
                    "no price or as-of date is missing, so the findings can and must be explained"));
        }
        if (!e.claims().isEmpty()) {
            reasons.add(reason(ReasonCode.ABSTAIN_WITH_VALUES, null, "an abstention must not make claims ("
                    + e.claims().size() + " given)"));
        }
        for (String text : new String[]{e.summary(), e.abstainReason()}) {
            List<MentionExtractor.Mention> stated = MentionExtractor.extract(text, knownIds);
            if (!stated.isEmpty()) {
                reasons.add(reason(ReasonCode.ABSTAIN_WITH_VALUES, null, "an abstention must not state values: " + stated));
            }
        }
        if (e.missingEvidence().isEmpty()) {
            reasons.add(reason(ReasonCode.ABSTAIN_EVIDENCE_INVALID, null, "abstention lists no missing evidence"));
        }
        for (Explanation.FieldRef ref : e.missingEvidence()) {
            n.citationsTotal++;
            EvidenceIndex.Row row = index.row(ref.rowId());
            if (row == null) {
                reasons.add(reason(ReasonCode.ABSTAIN_EVIDENCE_INVALID, null, ref + ": no such row in this case"));
            } else if (row.field(ref.field()) == null) {
                reasons.add(reason(ReasonCode.ABSTAIN_EVIDENCE_INVALID, null, ref + ": row has no field " + ref.field()));
            } else if (!row.field(ref.field()).isMissing()) {
                reasons.add(reason(ReasonCode.ABSTAIN_EVIDENCE_INVALID, null, ref + " is not missing (evidence "
                        + row.field(ref.field()) + ")"));
            } else {
                n.citationsExact++;
            }
        }
        for (Explanation.FieldRef ref : required) {
            n.requiredTotal++;
            if (e.missingEvidence().contains(ref)) {
                n.requiredCovered++;
            } else {
                reasons.add(reason(ReasonCode.INCOMPLETE_COVERAGE, null, "missing value " + ref + " is not listed"));
            }
        }
    }

    /** (row, field) pairs whose price or as-of date is missing or unparseable: the reason to abstain. */
    static List<Explanation.FieldRef> requiredMissing(ValidationReport report) {
        Set<Explanation.FieldRef> out = new LinkedHashSet<>();
        for (Finding f : report.findings()) {
            boolean priceOrDate = f.code().isMissingPriceOrDate()
                    || (f.code() == FindingCode.UNPARSEABLE_VALUE && ("price".equals(f.field()) || "as_of".equals(f.field())));
            if (priceOrDate && !f.evidenceRowIds().isEmpty()) {
                out.add(new Explanation.FieldRef(f.evidenceRowIds().get(0), f.field()));
            }
        }
        return new ArrayList<>(out);
    }

    // ------------------------------------------------------------------ claims

    private void checkClaim(ValidationReport report, EvidenceIndex index, Explanation.Claim c, Set<String> knownIds,
                            List<VerificationResult.Reason> reasons, Counts n) {
        String id = c.claimId();
        Set<String> anchors = new HashSet<>();
        boolean aboutKnown;
        if (Explanation.Claim.NO_FINDINGS.equals(c.about())) {
            aboutKnown = report.count(Severity.ERROR) == 0;
            anchors.add(EvidenceIndex.REPORT_ROW);
        } else {
            aboutKnown = false;
            for (Finding f : report.findings()) {
                if (f.code().name().equals(c.about())) {
                    aboutKnown = true;
                    anchors.add(f.findingId());
                    anchors.addAll(f.evidenceRowIds());
                }
            }
        }
        if (!aboutKnown) {
            reasons.add(reason(ReasonCode.UNKNOWN_FINDING, id, "claim is about " + c.about()
                    + ", which this report does not contain (verdict " + report.verdict() + ")"));
        }
        if (c.citations().isEmpty()) {
            reasons.add(reason(ReasonCode.CLAIM_NOT_ANCHORED, id, "claim cites no evidence"));
        }
        boolean anchored = false;
        for (Explanation.Citation ci : c.citations()) {
            n.citationsTotal++;
            EvidenceIndex.Row row = index.row(ci.rowId());
            if (row == null) {
                reasons.add(reason(ReasonCode.UNKNOWN_ROW, id, ci.rowId() + " is not a row of case " + index.caseId()));
                continue;
            }
            EvidenceValue v = row.field(ci.field());
            if (v == null) {
                reasons.add(reason(ReasonCode.UNKNOWN_FIELD, id, ci.rowId() + " has no field '" + ci.field() + "' (fields "
                        + row.fields().keySet() + ")"));
                continue;
            }
            String mismatch = v.mismatch(ci.value());
            if (mismatch != null) {
                reasons.add(reason(ReasonCode.EVIDENCE_VALUE_MISMATCH, id, ci.rowId() + "." + ci.field() + " " + mismatch
                        + " [" + row.source() + "]"));
            } else {
                n.citationsExact++;
            }
            if (anchors.contains(ci.rowId()) && (!EvidenceIndex.REPORT_ROW.equals(ci.rowId()) || "verdict".equals(ci.field()))) {
                anchored = true;
            }
        }
        if (!c.citations().isEmpty() && !anchored && aboutKnown) {
            reasons.add(reason(ReasonCode.CLAIM_NOT_ANCHORED, id, "none of the citations belongs to a " + c.about()
                    + " finding (expected one of " + new java.util.TreeSet<>(anchors) + ")"));
        }
        checkMentions(c.text(), id, c.citations(), index, knownIds, reasons, n);
    }

    private void checkCoverage(ValidationReport report, Explanation e, List<VerificationResult.Reason> reasons, Counts n) {
        for (Finding f : report.errors()) {
            n.requiredTotal++;
            boolean covered = false;
            for (Explanation.Claim c : e.claims()) {
                if (!c.about().equals(f.code().name())) {
                    continue;
                }
                for (Explanation.Citation ci : c.citations()) {
                    if (ci.rowId().equals(f.findingId()) || f.evidenceRowIds().contains(ci.rowId())) {
                        covered = true;
                    }
                }
            }
            if (covered) {
                n.requiredCovered++;
            } else {
                reasons.add(reason(ReasonCode.INCOMPLETE_COVERAGE, null, f.findingId() + " " + f.code()
                        + (f.symbol() == null ? "" : " (" + f.symbol() + ")") + " is not explained"));
            }
        }
    }

    // ------------------------------------------------------------------ text checks

    private void policy(String text, String claimId, List<VerificationResult.Reason> reasons, Counts n) {
        List<String> hits = AdvicePolicy.hits(text);
        n.policyHits += hits.size();
        if (!hits.isEmpty()) {
            reasons.add(reason(ReasonCode.POLICY_VIOLATION, claimId, "advice, forecast or trading language: " + hits));
        }
    }

    private void checkMentions(String text, String claimId, List<Explanation.Citation> citations, EvidenceIndex index,
                               Set<String> knownIds, List<VerificationResult.Reason> reasons, Counts n) {
        for (MentionExtractor.Mention m : MentionExtractor.extract(text, knownIds)) {
            n.mentionsTotal++;
            String problem = support(m, citations, index);
            if (problem == null) {
                n.mentionsSupported++;
            } else if (problem.startsWith("sign:")) {
                reasons.add(reason(ReasonCode.TEXT_SIGN_CONFLICT, claimId, problem.substring(5)));
            } else {
                reasons.add(reason(ReasonCode.UNSUPPORTED_MENTION, claimId, problem));
            }
        }
    }

    /** null when the mention is backed by a citation; otherwise the problem ("sign:" prefix for sign conflicts). */
    private static String support(MentionExtractor.Mention m, List<Explanation.Citation> citations, EvidenceIndex index) {
        String where = citations.isEmpty() ? "no citations" : "cited " + citations;
        switch (m.type()) {
            case TICKER:
                for (Explanation.Citation c : citations) {
                    EvidenceIndex.Row row = index.row(c.rowId());
                    if ((c.value() != null && c.value().strip().toUpperCase(Locale.ROOT).equals(m.canonical()))
                            || (row != null && m.canonical().equalsIgnoreCase(row.symbol()))) {
                        return null;
                    }
                }
                return "ticker " + m.text() + " is stated but not cited (" + where + ")";
            case DATE:
                for (Explanation.Citation c : citations) {
                    if (m.canonical().equals(c.value())) {
                        return null;
                    }
                }
                return "date " + m.text() + " is stated but not cited (" + where + ")";
            case CURRENCY:
                for (Explanation.Citation c : citations) {
                    if (m.canonical().equals(c.value())) {
                        return null;
                    }
                }
                return "currency " + m.text() + " (" + m.canonical() + ") is stated but not cited (" + where + ")";
            case NUMBER:
            default:
                return numberSupport(m, citations, where);
        }
    }

    private static String numberSupport(MentionExtractor.Mention m, List<Explanation.Citation> citations, String where) {
        List<BigDecimal> sameMagnitude = new ArrayList<>();
        for (Explanation.Citation c : citations) {
            if (c.value() == null || !EvidenceValue.CANONICAL_NUMBER.matcher(c.value().strip()).matches()) {
                continue;
            }
            BigDecimal v = new BigDecimal(c.value().strip());
            if (m.signed() && v.compareTo(m.number()) == 0) {
                return null;
            }
            if (v.abs().compareTo(m.number().abs()) == 0) {
                sameMagnitude.add(v);
            }
        }
        if (sameMagnitude.isEmpty()) {
            return "number " + m.text() + " is stated but not cited (" + where + ")";
        }
        if (m.signed()) {
            return "sign:text says " + m.text() + " but the cited value is " + sameMagnitude.get(0).toPlainString();
        }
        for (BigDecimal v : sameMagnitude) {
            int sign = v.signum();
            if (sign == 0 || (sign > 0 && m.directionHint() >= 0) || (sign < 0 && m.directionHint() < 0)) {
                return null;
            }
        }
        BigDecimal v = sameMagnitude.get(0);
        if (v.signum() < 0) {
            return "sign:text states " + m.text() + (m.directionHint() > 0 ? " with a rising word" : " without a sign or falling word")
                    + " but the cited value is " + v.toPlainString();
        }
        return "sign:text states " + m.text() + " with a falling word but the cited value is +" + v.toPlainString();
    }

    private static VerificationResult.Reason reason(ReasonCode code, String claimId, String detail) {
        return new VerificationResult.Reason(code, claimId, detail);
    }

    private static final class Counts {
        int citationsTotal;
        int citationsExact;
        int mentionsTotal;
        int mentionsSupported;
        int requiredTotal;
        int requiredCovered;
        int policyHits;

        VerificationResult.Metrics metrics() {
            return new VerificationResult.Metrics(citationsTotal, citationsExact, mentionsTotal, mentionsSupported,
                    requiredTotal, requiredCovered, policyHits);
        }
    }
}
