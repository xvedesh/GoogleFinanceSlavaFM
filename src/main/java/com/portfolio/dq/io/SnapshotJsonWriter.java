package com.portfolio.dq.io;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.portfolio.dq.model.MarketSnapshot;
import com.portfolio.dq.model.RawQuote;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** Serializes a snapshot in the same shape {@link SnapshotJsonReader} reads (used for UI captures). */
public final class SnapshotJsonWriter {

    private SnapshotJsonWriter() {
    }

    public static String toJson(MarketSnapshot s, String capturedFrom, String capturedBy) {
        JsonObject o = new JsonObject();
        o.addProperty("synthetic", true);
        o.addProperty("snapshot_id", s.snapshotId());
        o.addProperty("kind", s.kind().name());
        o.addProperty("meta_row_id", s.metaRowId());
        o.addProperty("locale", s.locale());
        o.addProperty("as_of", s.asOf());
        if (!s.assumptions().isEmpty()) {
            JsonArray assumed = new JsonArray();
            s.assumptions().forEach(assumed::add);
            o.add("assumptions", assumed);
        }
        if (capturedFrom != null) {
            o.addProperty("captured_from", capturedFrom);
        }
        if (capturedBy != null) {
            o.addProperty("captured_by", capturedBy);
        }
        JsonArray rows = new JsonArray();
        for (RawQuote q : s.rows()) {
            JsonObject r = new JsonObject();
            for (Map.Entry<String, String> e : q.fields().entrySet()) {
                r.addProperty(e.getKey(), e.getValue());
            }
            rows.add(r);
        }
        o.add("rows", rows);
        return new GsonBuilder().setPrettyPrinting().serializeNulls().disableHtmlEscaping().create().toJson(o) + "\n";
    }

    public static void write(MarketSnapshot s, String capturedFrom, String capturedBy, Path file) {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.write(file, toJson(s, capturedFrom, capturedBy).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write " + file, e);
        }
    }
}
