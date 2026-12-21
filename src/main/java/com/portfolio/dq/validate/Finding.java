package com.portfolio.dq.validate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One deterministic finding. {@link #evidenceRowIds()} are the fixture rows that prove it (row-level provenance);
 * {@link #facts()} are values the validator computed (e.g. age_days) in canonical form.
 */
public final class Finding {

    private final String findingId;
    private final FindingCode code;
    private final Severity severity;
    private final String scope;
    private final String symbol;
    private final String field;
    private final String expected;
    private final String actual;
    private final List<String> evidenceRowIds;
    private final Map<String, String> facts;
    private final String message;

    public Finding(String findingId, FindingCode code, Severity severity, String scope, String symbol, String field,
                   String expected, String actual, List<String> evidenceRowIds, Map<String, String> facts,
                   String message) {
        this.findingId = Objects.requireNonNull(findingId, "findingId");
        this.code = Objects.requireNonNull(code, "code");
        this.severity = Objects.requireNonNull(severity, "severity");
        this.scope = Objects.requireNonNull(scope, "scope");
        this.symbol = symbol;
        this.field = field;
        this.expected = expected;
        this.actual = actual;
        this.evidenceRowIds = Collections.unmodifiableList(new ArrayList<>(evidenceRowIds));
        this.facts = Collections.unmodifiableMap(new LinkedHashMap<>(facts));
        this.message = Objects.requireNonNull(message, "message");
    }

    public String findingId() { return findingId; }
    public FindingCode code() { return code; }
    public Severity severity() { return severity; }
    /** WATCHLIST, UI, FEED, UI_VS_WATCHLIST or UI_VS_FEED. */
    public String scope() { return scope; }
    public String symbol() { return symbol; }
    public String field() { return field; }
    public String expected() { return expected; }
    public String actual() { return actual; }
    public List<String> evidenceRowIds() { return evidenceRowIds; }
    public Map<String, String> facts() { return facts; }
    public String message() { return message; }

    /** One line, used in assertion messages, the demo and the scorecard. */
    public String oneLine() {
        return findingId + " " + code + " [" + severity + "] " + message + " (evidence " + evidenceRowIds + ")";
    }

    @Override
    public String toString() {
        return oneLine();
    }
}
