package com.portfolio.dq.io;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Maps watchlist header names (case-insensitive) to column positions and rejects unknown/duplicate columns. */
final class HeaderIndex {

    static final Set<String> KNOWN = Set.of("row_id", "symbol", "currency", "added_on");
    private final Map<String, Integer> positions;
    private final int width;

    private HeaderIndex(Map<String, Integer> positions, int width) {
        this.positions = positions;
        this.width = width;
    }

    static HeaderIndex of(List<String> header, String file) {
        Map<String, Integer> pos = new LinkedHashMap<>();
        int width = 0;
        for (int i = 0; i < header.size(); i++) {
            String h = header.get(i).strip().toLowerCase(Locale.ROOT);
            if (h.isEmpty()) {
                continue;
            }
            if (!KNOWN.contains(h)) {
                throw new IllegalArgumentException(file + ": unknown column '" + header.get(i) + "', expected " + KNOWN);
            }
            if (pos.put(h, i) != null) {
                throw new IllegalArgumentException(file + ": duplicate column '" + h + "'");
            }
            width = i + 1;
        }
        for (String required : new String[]{"row_id", "symbol"}) {
            if (!pos.containsKey(required)) {
                throw new IllegalArgumentException(file + ": missing required column '" + required + "'");
            }
        }
        return new HeaderIndex(pos, width);
    }

    Map<String, String> values(List<String> cells, String where) {
        for (int i = width; i < cells.size(); i++) {
            if (!cells.get(i).isBlank()) {
                throw new IllegalArgumentException(where + ": value '" + cells.get(i) + "' outside the header columns");
            }
        }
        Map<String, String> v = new LinkedHashMap<>();
        positions.forEach((name, i) -> v.put(name, i < cells.size() ? cells.get(i).strip() : ""));
        return v;
    }
}
