package com.portfolio.explain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * An advisory explanation of an already-computed validation report (schema {@value #SCHEMA_VERSION}).
 * It never carries or changes the verdict; it can only be accepted or rejected by {@link ExplanationVerifier}.
 */
public final class Explanation {

    /**
     * v2 (after review): every ticker, date, number and currency in a text carries an inline marker
     * {@code [ROW-ID.field]} right after it, so the verifier can bind it to one evidence value.
     */
    public static final String SCHEMA_VERSION = "grounded-explanation/v2";

    public enum Status { EXPLAINED, ABSTAIN }

    /** A cited evidence value: row id + field + the value the explanation claims that field has. */
    public static final class Citation {
        private final String rowId;
        private final String field;
        private final String value;

        public Citation(String rowId, String field, String value) {
            this.rowId = Objects.requireNonNull(rowId, "row_id");
            this.field = Objects.requireNonNull(field, "field");
            this.value = value;
        }

        public String rowId() { return rowId; }
        public String field() { return field; }
        /** Canonical value as cited; null asserts the evidence is missing. */
        public String value() { return value; }

        @Override
        public String toString() {
            return rowId + "." + field + "=" + value;
        }
    }

    /** One claim about one finding code (or NO_FINDINGS for a passing report). */
    public static final class Claim {
        public static final String NO_FINDINGS = "NO_FINDINGS";

        private final String claimId;
        private final String about;
        private final String text;
        private final List<Citation> citations;

        public Claim(String claimId, String about, String text, List<Citation> citations) {
            this.claimId = Objects.requireNonNull(claimId, "claim_id");
            this.about = Objects.requireNonNull(about, "about");
            this.text = Objects.requireNonNull(text, "text");
            this.citations = Collections.unmodifiableList(new ArrayList<>(citations));
        }

        public String claimId() { return claimId; }
        public String about() { return about; }
        public String text() { return text; }
        public List<Citation> citations() { return citations; }
    }

    /** A (row, field) the explanation says is missing, which is why it abstains. */
    public static final class FieldRef {
        private final String rowId;
        private final String field;

        public FieldRef(String rowId, String field) {
            this.rowId = Objects.requireNonNull(rowId, "row_id");
            this.field = Objects.requireNonNull(field, "field");
        }

        public String rowId() { return rowId; }
        public String field() { return field; }

        @Override
        public boolean equals(Object o) {
            return o instanceof FieldRef && rowId.equals(((FieldRef) o).rowId) && field.equals(((FieldRef) o).field);
        }

        @Override
        public int hashCode() {
            return Objects.hash(rowId, field);
        }

        @Override
        public String toString() {
            return rowId + "." + field;
        }
    }

    /** Who or what produced the explanation. {@code modelCall} is true only for an observed live model call. */
    public static final class Provenance {
        private final String producer;
        private final String authoredBy;
        private final String authoredOn;
        private final boolean modelCall;
        private final String note;

        public Provenance(String producer, String authoredBy, String authoredOn, boolean modelCall, String note) {
            this.producer = Objects.requireNonNull(producer, "producer");
            this.authoredBy = Objects.requireNonNull(authoredBy, "authored_by");
            this.authoredOn = Objects.requireNonNull(authoredOn, "authored_on");
            this.modelCall = modelCall;
            this.note = note;
        }

        public String producer() { return producer; }
        public String authoredBy() { return authoredBy; }
        public String authoredOn() { return authoredOn; }
        public boolean modelCall() { return modelCall; }
        public String note() { return note; }
    }

    private final String schemaVersion;
    private final String explanationId;
    private final String caseId;
    private final Status status;
    private final String abstainReason;
    private final String summary;
    private final List<Claim> claims;
    private final List<FieldRef> missingEvidence;
    private final Provenance provenance;

    public Explanation(String schemaVersion, String explanationId, String caseId, Status status, String abstainReason,
                       String summary, List<Claim> claims, List<FieldRef> missingEvidence, Provenance provenance) {
        this.schemaVersion = Objects.requireNonNull(schemaVersion, "schema_version");
        this.explanationId = Objects.requireNonNull(explanationId, "explanation_id");
        this.caseId = Objects.requireNonNull(caseId, "case_id");
        this.status = Objects.requireNonNull(status, "status");
        this.abstainReason = abstainReason;
        this.summary = Objects.requireNonNull(summary, "summary");
        this.claims = Collections.unmodifiableList(new ArrayList<>(claims));
        this.missingEvidence = Collections.unmodifiableList(new ArrayList<>(missingEvidence));
        this.provenance = Objects.requireNonNull(provenance, "provenance");
    }

    public String schemaVersion() { return schemaVersion; }
    public String explanationId() { return explanationId; }
    public String caseId() { return caseId; }
    public Status status() { return status; }
    public String abstainReason() { return abstainReason; }
    public String summary() { return summary; }
    public List<Claim> claims() { return claims; }
    public List<FieldRef> missingEvidence() { return missingEvidence; }
    public Provenance provenance() { return provenance; }
}
