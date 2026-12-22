package com.portfolio.dq.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * A typed, still-unparsed market snapshot: what one source (UI capture or reference feed) showed.
 * The Selenium page-reading layer produces this for HTML pages; the JSON reader produces it for feeds.
 */
public final class MarketSnapshot {

    /** Assumption marker: the source declared no locale and {@link #locale()} is a default, not a fact. */
    public static final String ASSUMED_LOCALE = "locale";

    private final String snapshotId;
    private final SourceKind kind;
    private final String metaRowId;
    private final String locale;
    private final String asOf;
    private final List<RawQuote> rows;
    private final SourceRef source;
    private final List<String> assumptions;

    public MarketSnapshot(String snapshotId, SourceKind kind, String metaRowId, String locale, String asOf,
                          List<RawQuote> rows, SourceRef source) {
        this(snapshotId, kind, metaRowId, locale, asOf, rows, source, List.of());
    }

    /**
     * @param assumptions values the reader had to assume rather than read (e.g. {@link #ASSUMED_LOCALE}); the
     *                    validator reports each one as a finding
     */
    public MarketSnapshot(String snapshotId, SourceKind kind, String metaRowId, String locale, String asOf,
                          List<RawQuote> rows, SourceRef source, List<String> assumptions) {
        this.snapshotId = Objects.requireNonNull(snapshotId, "snapshotId");
        this.kind = Objects.requireNonNull(kind, "kind");
        this.metaRowId = Objects.requireNonNull(metaRowId, "metaRowId");
        this.locale = Objects.requireNonNull(locale, "locale");
        this.asOf = asOf;
        this.rows = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(rows, "rows")));
        this.source = Objects.requireNonNull(source, "source");
        this.assumptions = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(assumptions, "assumptions")));
    }

    public String snapshotId() { return snapshotId; }
    public SourceKind kind() { return kind; }
    /** Row id under which snapshot-level facts (as-of date, locale) are cited, e.g. "UI-S-00". */
    public String metaRowId() { return metaRowId; }
    /** BCP-47 tag that declares how numbers/dates are formatted ("und" = canonical feed format). */
    public String locale() { return locale; }
    /** As-of date text exactly as displayed; null when the source shows none. */
    public String asOf() { return asOf; }
    public List<RawQuote> rows() { return rows; }
    public SourceRef source() { return source; }
    /** What the reader assumed instead of reading; empty when everything was read from the source. */
    public List<String> assumptions() { return assumptions; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MarketSnapshot)) return false;
        MarketSnapshot other = (MarketSnapshot) o;
        return snapshotId.equals(other.snapshotId) && kind == other.kind && metaRowId.equals(other.metaRowId)
                && locale.equals(other.locale) && Objects.equals(asOf, other.asOf) && rows.equals(other.rows)
                && assumptions.equals(other.assumptions);
    }

    @Override
    public int hashCode() {
        return Objects.hash(snapshotId, kind, metaRowId, locale, asOf, rows, assumptions);
    }
}
