package com.portfolio.dq.io;

import com.portfolio.dq.model.SourceRef;
import com.portfolio.dq.model.WatchlistRow;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Reads a watchlist CSV with header {@code row_id,symbol,currency,added_on} (any column order; currency and
 * added_on optional). Malformed fixtures fail loudly with the file and line number.
 */
public final class WatchlistCsvReader {

    private WatchlistCsvReader() {
    }

    public static List<WatchlistRow> read(Path file) {
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read watchlist " + file, e);
        }
        String name = file.getFileName().toString();
        if (lines.isEmpty()) {
            throw new IllegalArgumentException(name + ": empty file, header expected");
        }
        String header = lines.get(0);
        if (header.startsWith("\uFEFF")) {
            header = header.substring(1);
        }
        HeaderIndex idx = HeaderIndex.of(splitCsvLine(header, name, 1), name);
        List<WatchlistRow> rows = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            int lineNo = i + 1;
            String line = lines.get(i);
            if (line.isBlank()) {
                continue;
            }
            List<String> cells = splitCsvLine(line, name, lineNo);
            Map<String, String> v = idx.values(cells, name + " line " + lineNo);
            rows.add(WatchlistFields.toRow(v, new SourceRef(name, "line " + lineNo), name + " line " + lineNo));
        }
        WatchlistFields.requireUniqueRowIds(rows, name);
        return rows;
    }

    /** RFC-4180 style split: commas, double-quoted fields, "" as an escaped quote. */
    static List<String> splitCsvLine(String line, String file, int lineNo) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        cur.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    cur.append(c);
                }
            } else if (c == '"') {
                if (cur.length() > 0) {
                    throw new IllegalArgumentException(file + " line " + lineNo + ": quote inside unquoted field");
                }
                quoted = true;
            } else if (c == ',') {
                out.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        if (quoted) {
            throw new IllegalArgumentException(file + " line " + lineNo + ": unterminated quoted field");
        }
        out.add(cur.toString());
        return out;
    }
}
