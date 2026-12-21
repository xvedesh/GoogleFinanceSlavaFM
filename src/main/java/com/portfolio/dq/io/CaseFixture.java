package com.portfolio.dq.io;

import com.portfolio.dq.model.MarketSnapshot;
import com.portfolio.dq.model.WatchlistRow;
import com.portfolio.dq.validate.PortfolioDataValidator;
import com.portfolio.dq.validate.ValidationPolicy;
import com.portfolio.dq.validate.ValidationReport;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One versioned, synthetic case: watchlist + UI capture (+ the HTML page it was captured from) + optional feed +
 * policy. {@link #labels()} are for scorers and tests only; nothing that produces an explanation may read them.
 */
public final class CaseFixture {

    /** Human-assigned expected outcome for the deterministic validator. */
    public static final class Labels {
        private final String expectedVerdict;
        private final List<String> expectedErrorCodes;

        public Labels(String expectedVerdict, List<String> expectedErrorCodes) {
            this.expectedVerdict = expectedVerdict;
            List<String> sorted = new ArrayList<>(expectedErrorCodes);
            Collections.sort(sorted);
            this.expectedErrorCodes = Collections.unmodifiableList(sorted);
        }

        public String expectedVerdict() { return expectedVerdict; }
        public List<String> expectedErrorCodes() { return expectedErrorCodes; }
    }

    private final String caseId;
    private final String title;
    private final Path caseDir;
    private final Path watchlistPath;
    private final List<WatchlistRow> watchlist;
    private final MarketSnapshot uiCapture;
    private final Path uiHtml;
    private final MarketSnapshot feed;
    private final ValidationPolicy policy;
    private final Labels labels;

    CaseFixture(String caseId, String title, Path caseDir, Path watchlistPath, List<WatchlistRow> watchlist,
                MarketSnapshot uiCapture, Path uiHtml, MarketSnapshot feed, ValidationPolicy policy, Labels labels) {
        this.caseId = caseId;
        this.title = title;
        this.caseDir = caseDir;
        this.watchlistPath = watchlistPath;
        this.watchlist = Collections.unmodifiableList(new ArrayList<>(watchlist));
        this.uiCapture = uiCapture;
        this.uiHtml = uiHtml;
        this.feed = feed;
        this.policy = policy;
        this.labels = labels;
    }

    public String caseId() { return caseId; }
    public String title() { return title; }
    public Path caseDir() { return caseDir; }
    public Path watchlistPath() { return watchlistPath; }
    public List<WatchlistRow> watchlist() { return watchlist; }
    /** Checked-in golden capture: what the Selenium page reader produces from {@link #uiHtml()}. */
    public MarketSnapshot uiCapture() { return uiCapture; }
    public Path uiHtml() { return uiHtml; }
    public MarketSnapshot feed() { return feed; }
    public ValidationPolicy policy() { return policy; }
    public Labels labels() { return labels; }

    public ValidationReport validate() {
        return validateWith(uiCapture);
    }

    /** Same case, but with a UI snapshot captured live from the local HTML page by the browser lane. */
    public ValidationReport validateWith(MarketSnapshot capturedUi) {
        return new PortfolioDataValidator().validate(caseId, watchlist, capturedUi, feed, policy);
    }
}
