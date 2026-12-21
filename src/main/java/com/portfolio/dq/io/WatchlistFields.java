package com.portfolio.dq.io;

import com.portfolio.dq.model.SourceRef;
import com.portfolio.dq.model.WatchlistRow;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Shared field rules for CSV and Excel watchlists so both formats produce identical typed rows. */
final class WatchlistFields {

    private WatchlistFields() {
    }

    static WatchlistRow toRow(Map<String, String> v, SourceRef source, String where) {
        String rowId = v.getOrDefault("row_id", "");
        if (rowId.isEmpty()) {
            throw new IllegalArgumentException(where + ": row_id is required (rows must be citable)");
        }
        String symbol = v.getOrDefault("symbol", "");
        String currency = emptyToNull(v.get("currency"));
        if (currency != null && !currency.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException(where + ": currency '" + currency + "' is not an ISO-4217 code");
        }
        String added = emptyToNull(v.get("added_on"));
        LocalDate addedOn = null;
        if (added != null) {
            try {
                addedOn = LocalDate.parse(added);
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException(where + ": added_on '" + added + "' is not an ISO date (yyyy-MM-dd)");
            }
        }
        return new WatchlistRow(rowId, symbol.isEmpty() ? null : symbol, currency, addedOn, source);
    }

    static void requireUniqueRowIds(List<WatchlistRow> rows, String file) {
        Set<String> seen = new HashSet<>();
        for (WatchlistRow r : rows) {
            if (!seen.add(r.rowId())) {
                throw new IllegalArgumentException(file + ": duplicate row_id " + r.rowId());
            }
        }
    }

    private static String emptyToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
