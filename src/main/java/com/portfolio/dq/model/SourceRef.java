package com.portfolio.dq.model;

import java.util.Objects;

/**
 * Row-level provenance: which file a value came from and where inside it
 * (CSV line, workbook row, JSON path or HTML row attribute).
 */
public final class SourceRef {

    private final String file;
    private final String locator;

    public SourceRef(String file, String locator) {
        this.file = Objects.requireNonNull(file, "file");
        this.locator = Objects.requireNonNull(locator, "locator");
    }

    public String file() {
        return file;
    }

    public String locator() {
        return locator;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof SourceRef)) return false;
        SourceRef other = (SourceRef) o;
        return file.equals(other.file) && locator.equals(other.locator);
    }

    @Override
    public int hashCode() {
        return Objects.hash(file, locator);
    }

    @Override
    public String toString() {
        return file + "#" + locator;
    }
}
