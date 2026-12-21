package com.portfolio.explain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Outcome of checking one explanation against the evidence. The validation verdict is not part of it and cannot be
 * changed by it: only the explanation is accepted or rejected.
 */
public final class VerificationResult {

    public enum Decision { ACCEPTED, REJECTED }

    public static final class Reason {
        private final ReasonCode code;
        private final String claimId;
        private final String detail;

        public Reason(ReasonCode code, String claimId, String detail) {
            this.code = code;
            this.claimId = claimId;
            this.detail = detail;
        }

        public ReasonCode code() { return code; }
        /** Claim the reason belongs to, or null for the summary / the whole document. */
        public String claimId() { return claimId; }
        public String detail() { return detail; }

        @Override
        public String toString() {
            return code + (claimId == null ? "" : " " + claimId) + ": " + detail;
        }
    }

    /** Counts behind the ratios. A ratio is null when its denominator is 0 (nothing to measure). */
    public static final class Metrics {
        final int citationsTotal;
        final int citationsExact;
        final int mentionsTotal;
        final int mentionsSupported;
        final int requiredTotal;
        final int requiredCovered;
        final int policyHits;

        Metrics(int citationsTotal, int citationsExact, int mentionsTotal, int mentionsSupported, int requiredTotal,
                int requiredCovered, int policyHits) {
            this.citationsTotal = citationsTotal;
            this.citationsExact = citationsExact;
            this.mentionsTotal = mentionsTotal;
            this.mentionsSupported = mentionsSupported;
            this.requiredTotal = requiredTotal;
            this.requiredCovered = requiredCovered;
            this.policyHits = policyHits;
        }

        /** Exact citations (or valid missing-evidence entries for an abstention) / all of them. */
        public Double structuredExactness() { return ratio(citationsExact, citationsTotal); }
        /** Text mentions backed by the claim's citations / all mentions. */
        public Double evidenceSupport() { return ratio(mentionsSupported, mentionsTotal); }
        /** Covered ERROR findings (or required missing values when abstaining) / required. */
        public Double findingCoverage() { return requiredTotal == 0 ? Double.valueOf(1.0) : ratio(requiredCovered, requiredTotal); }
        public int policyHits() { return policyHits; }
        public int citationsTotal() { return citationsTotal; }
        public int citationsExact() { return citationsExact; }
        public int mentionsTotal() { return mentionsTotal; }
        public int mentionsSupported() { return mentionsSupported; }

        private static Double ratio(int a, int b) {
            return b == 0 ? null : Double.valueOf((double) a / b);
        }
    }

    private final String explanationId;
    private final String caseId;
    private final List<Reason> reasons;
    private final Metrics metrics;

    VerificationResult(String explanationId, String caseId, List<Reason> reasons, Metrics metrics) {
        this.explanationId = explanationId;
        this.caseId = caseId;
        this.reasons = Collections.unmodifiableList(new ArrayList<>(reasons));
        this.metrics = metrics;
    }

    public String explanationId() { return explanationId; }
    public String caseId() { return caseId; }
    public Decision decision() { return reasons.isEmpty() ? Decision.ACCEPTED : Decision.REJECTED; }
    public List<Reason> reasons() { return reasons; }
    public Metrics metrics() { return metrics; }

    /** Distinct reason codes, sorted (what explanation labels are compared with). */
    public List<String> reasonCodes() {
        return reasons.stream().map(r -> r.code().name()).collect(Collectors.toCollection(TreeSet::new))
                .stream().collect(Collectors.toList());
    }

    public String summaryLine() {
        return explanationId + " " + decision() + (reasons.isEmpty() ? "" : " " + reasons);
    }
}
