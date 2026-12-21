package com.portfolio.explain;

import com.portfolio.dq.model.ParsedQuote;
import com.portfolio.dq.model.ParsedSnapshot;
import com.portfolio.dq.model.WatchlistRow;
import com.portfolio.dq.validate.Finding;
import com.portfolio.dq.validate.Severity;
import com.portfolio.dq.validate.ValidationPolicy;
import com.portfolio.dq.validate.ValidationReport;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Everything an explanation may cite, keyed by row id: watchlist rows, UI and feed rows, snapshot meta rows, the
 * policy row, one row per finding (its facts) and a REPORT row (verdict and counts). It is built only from the
 * already-computed {@link ValidationReport}; case labels are never part of it.
 */
public final class EvidenceIndex {

    public enum RowKind { WATCHLIST, UI_META, UI_ROW, FEED_META, FEED_ROW, POLICY, FINDING, REPORT }

    public static final String REPORT_ROW = "REPORT";

    /** One citable row with its provenance (fixture file and locator, or "validator"). */
    public static final class Row {
        private final String rowId;
        private final RowKind kind;
        private final String source;
        private final Map<String, EvidenceValue> fields;

        Row(String rowId, RowKind kind, String source, Map<String, EvidenceValue> fields) {
            this.rowId = rowId;
            this.kind = kind;
            this.source = source;
            this.fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
        }

        public String rowId() { return rowId; }
        public RowKind kind() { return kind; }
        public String source() { return source; }
        public Map<String, EvidenceValue> fields() { return fields; }

        public EvidenceValue field(String name) {
            return fields.get(name);
        }

        /** The row's ticker, when it has one. */
        public String symbol() {
            EvidenceValue v = fields.get("symbol");
            return v == null ? null : v.canonical();
        }
    }

    private final String caseId;
    private final Map<String, Row> rows;

    private EvidenceIndex(String caseId, Map<String, Row> rows) {
        this.caseId = caseId;
        this.rows = Collections.unmodifiableMap(rows);
    }

    public static EvidenceIndex from(ValidationReport report) {
        Builder b = new Builder();
        for (WatchlistRow w : report.watchlist()) {
            b.put(w.rowId(), RowKind.WATCHLIST, String.valueOf(w.source()), kv(
                    "symbol", EvidenceValue.symbol(w.symbol()),
                    "currency", EvidenceValue.currency(w.expectedCurrency()),
                    "added_on", EvidenceValue.date(w.addedOn())));
        }
        addSnapshot(b, report.ui(), RowKind.UI_META, RowKind.UI_ROW);
        if (report.feed() != null) {
            addSnapshot(b, report.feed(), RowKind.FEED_META, RowKind.FEED_ROW);
        }
        ValidationPolicy p = report.policy();
        b.put(p.rowId(), RowKind.POLICY, "case.json#policy", kv(
                "reference_date", EvidenceValue.date(p.referenceDate()),
                "max_age_days", EvidenceValue.integer((long) p.maxAgeDays()),
                "price_tolerance", EvidenceValue.decimal(p.priceTolerance()),
                "percent_tolerance", EvidenceValue.decimal(p.percentTolerance())));
        for (Finding f : report.findings()) {
            Map<String, EvidenceValue> fields = kv(
                    "code", EvidenceValue.text(f.code().name()),
                    "severity", EvidenceValue.text(f.severity().name()),
                    "scope", EvidenceValue.text(f.scope()),
                    "symbol", EvidenceValue.symbol(f.symbol()),
                    "field", EvidenceValue.text(f.field()),
                    "expected", EvidenceValue.text(f.expected()),
                    "actual", EvidenceValue.text(f.actual()));
            for (Map.Entry<String, String> fact : f.facts().entrySet()) {
                fields.put(fact.getKey(), EvidenceValue.fact(fact.getKey(), fact.getValue()));
            }
            b.put(f.findingId(), RowKind.FINDING, "validator (evidence " + f.evidenceRowIds() + ")", fields);
        }
        b.put(REPORT_ROW, RowKind.REPORT, "validator", kv(
                "verdict", EvidenceValue.text(report.verdict().name()),
                "error_count", EvidenceValue.integer(report.count(Severity.ERROR)),
                "warning_count", EvidenceValue.integer(report.count(Severity.WARN)),
                "info_count", EvidenceValue.integer(report.count(Severity.INFO)),
                "watchlist_count", EvidenceValue.integer((long) report.watchlist().size()),
                "present_count", EvidenceValue.integer((long) report.membership().present().size()),
                "missing_count", EvidenceValue.integer((long) report.membership().missing().size()),
                "unexpected_count", EvidenceValue.integer((long) report.membership().unexpected().size()),
                "ui_age_days", EvidenceValue.integer(report.uiAgeDays()),
                "positive_count", EvidenceValue.integer((long) report.positiveMovers().size())));
        return new EvidenceIndex(report.caseId(), b.rows);
    }

    private static void addSnapshot(Builder b, ParsedSnapshot s, RowKind metaKind, RowKind rowKind) {
        b.put(s.metaRowId(), metaKind, String.valueOf(s.raw().source()), kv(
                "snapshot_id", EvidenceValue.text(s.snapshotId()),
                "locale", EvidenceValue.text(s.raw().locale()),
                "as_of", EvidenceValue.date(s.asOf().isOk() ? s.asOf().value() : null)));
        for (ParsedQuote q : s.quotes()) {
            b.put(q.rowId(), rowKind, String.valueOf(q.raw().source()), kv(
                    "symbol", EvidenceValue.symbol(q.symbol()),
                    "name", EvidenceValue.text(q.raw().name()),
                    "price", EvidenceValue.decimal(q.price().isOk() ? q.price().value() : null),
                    "currency", EvidenceValue.currency(q.currency().isOk() ? q.currency().value() : null),
                    "change", EvidenceValue.decimal(q.change().isOk() ? q.change().value() : null),
                    "change_percent", EvidenceValue.decimal(q.changePercent().isOk() ? q.changePercent().value() : null),
                    "direction", EvidenceValue.text(q.directionCue().isOk() ? q.directionCue().value().wire() : null)));
        }
    }

    private static Map<String, EvidenceValue> kv(Object... keyValues) {
        Map<String, EvidenceValue> m = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            m.put((String) keyValues[i], (EvidenceValue) keyValues[i + 1]);
        }
        return m;
    }

    private static final class Builder {
        private final Map<String, Row> rows = new LinkedHashMap<>();

        void put(String rowId, RowKind kind, String source, Map<String, EvidenceValue> fields) {
            Objects.requireNonNull(rowId, "rowId");
            if (rows.containsKey(rowId)) {
                throw new IllegalStateException("row id " + rowId + " is used twice; evidence rows must be unique");
            }
            rows.put(rowId, new Row(rowId, kind, source, fields));
        }
    }

    public String caseId() {
        return caseId;
    }

    public Row row(String rowId) {
        return rows.get(rowId);
    }

    public Map<String, Row> rows() {
        return rows;
    }

    public List<String> rowIds() {
        return new ArrayList<>(rows.keySet());
    }
}
