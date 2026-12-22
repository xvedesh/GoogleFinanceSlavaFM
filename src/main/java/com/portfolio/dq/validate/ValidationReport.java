package com.portfolio.dq.validate;

import com.portfolio.dq.model.ParsedSnapshot;
import com.portfolio.dq.model.WatchlistRow;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * The validator's complete, immutable output: verdict, findings and the derived facts that explanations may cite.
 * Nothing downstream can change it.
 */
public final class ValidationReport {

    /** A watchlist ticker whose parsed daily change is strictly positive (the legacy "positive dynamic" question). */
    public static final class PositiveMover {
        private final String symbol;
        private final String rowId;
        private final BigDecimal changePercent;

        public PositiveMover(String symbol, String rowId, BigDecimal changePercent) {
            this.symbol = symbol;
            this.rowId = rowId;
            this.changePercent = changePercent;
        }

        public String symbol() { return symbol; }
        public String rowId() { return rowId; }
        public BigDecimal changePercent() { return changePercent; }

        @Override
        public String toString() {
            return symbol + "(" + rowId + ", " + changePercent.toPlainString() + "%)";
        }
    }

    private final String caseId;
    private final Verdict verdict;
    private final List<Finding> findings;
    private final TickerMembership membership;
    private final List<PositiveMover> positiveMovers;
    private final Long uiAgeDays;
    private final ValidationPolicy policy;
    private final List<WatchlistRow> watchlist;
    private final ParsedSnapshot ui;
    private final ParsedSnapshot feed;

    ValidationReport(String caseId, List<Finding> findings, TickerMembership membership,
                     List<PositiveMover> positiveMovers, Long uiAgeDays, ValidationPolicy policy,
                     List<WatchlistRow> watchlist, ParsedSnapshot ui, ParsedSnapshot feed) {
        this.caseId = Objects.requireNonNull(caseId, "caseId");
        this.findings = Collections.unmodifiableList(new ArrayList<>(findings));
        this.verdict = this.findings.stream().anyMatch(f -> f.severity() == Severity.ERROR) ? Verdict.FAIL : Verdict.PASS;
        this.membership = membership;
        this.positiveMovers = Collections.unmodifiableList(new ArrayList<>(positiveMovers));
        this.uiAgeDays = uiAgeDays;
        this.policy = policy;
        this.watchlist = Collections.unmodifiableList(new ArrayList<>(watchlist));
        this.ui = ui;
        this.feed = feed;
    }

    public String caseId() { return caseId; }
    public Verdict verdict() { return verdict; }
    public List<Finding> findings() { return findings; }
    public TickerMembership membership() { return membership; }
    public List<PositiveMover> positiveMovers() { return positiveMovers; }
    /** Age of the UI snapshot in days relative to the policy reference date; null when the as-of date is unusable. */
    public Long uiAgeDays() { return uiAgeDays; }
    public ValidationPolicy policy() { return policy; }
    public List<WatchlistRow> watchlist() { return watchlist; }
    public ParsedSnapshot ui() { return ui; }
    /** Reference feed, or null when the case has none. */
    public ParsedSnapshot feed() { return feed; }

    public LocalDate uiAsOf() {
        return ui.asOf().isOk() ? ui.asOf().value() : null;
    }

    public List<Finding> errors() {
        return findings.stream().filter(f -> f.severity() == Severity.ERROR).collect(Collectors.toList());
    }

    public long count(Severity severity) {
        return findings.stream().filter(f -> f.severity() == severity).count();
    }

    /** Sorted ERROR codes (a multiset as a list); this is what case labels are compared with. */
    public List<String> errorCodes() {
        return errors().stream().map(f -> f.code().name()).sorted().collect(Collectors.toList());
    }

    public boolean hasMissingPriceOrDate() {
        return findings.stream().anyMatch(f -> f.code().isMissingPriceOrDate()
                || (f.code() == FindingCode.UNPARSEABLE_VALUE && ("price".equals(f.field()) || "as_of".equals(f.field()))));
    }

    public String summaryLine() {
        if (findings.isEmpty()) {
            return caseId + " " + verdict + " (no findings)";
        }
        return caseId + " " + verdict + ": " + findings.stream().map(Finding::oneLine).collect(Collectors.joining("; "));
    }
}
