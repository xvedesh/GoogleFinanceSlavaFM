package com.portfolio.dq.model;

/** Where a snapshot came from. */
public enum SourceKind {
    /** Read from a rendered page by the Selenium page-reading layer (or its checked-in golden capture). */
    UI_HTML_CAPTURE,
    /** An independent machine-readable reference feed used for source-to-target reconciliation. */
    JSON_FEED
}
