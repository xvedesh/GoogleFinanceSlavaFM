package com.portfolio.dq.io;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.portfolio.dq.model.MarketSnapshot;
import com.portfolio.dq.model.RawQuote;
import com.portfolio.dq.model.SourceKind;
import com.portfolio.dq.model.SourceRef;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Reads a JSON snapshot (golden UI capture or reference feed) into a {@link MarketSnapshot}. */
public final class SnapshotJsonReader {

    static final Set<String> TOP = Set.of("snapshot_id", "kind", "meta_row_id", "locale", "as_of", "rows",
            "synthetic", "note", "captured_from", "captured_by", "assumptions");
    static final Set<String> ROW = Set.of("row_id", "symbol", "name", "price", "currency", "change",
            "change_percent", "direction");

    private SnapshotJsonReader() {
    }

    public static MarketSnapshot read(Path file) {
        String name = file.getFileName().toString();
        JsonObject o = Json.readObject(file);
        Json.requireOnly(o, TOP, name);
        if (!Json.optBoolean(o, "synthetic", false, name)) {
            throw new IllegalArgumentException(name + ": fixtures must declare \"synthetic\": true");
        }
        String kindText = Json.requireString(o, "kind", name);
        SourceKind kind;
        try {
            kind = SourceKind.valueOf(kindText);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(name + ": unknown kind '" + kindText + "'");
        }
        JsonElement rowsEl = o.get("rows");
        if (rowsEl == null || !rowsEl.isJsonArray()) {
            throw new IllegalArgumentException(name + ": 'rows' array is required");
        }
        JsonArray arr = rowsEl.getAsJsonArray();
        List<RawQuote> rows = new ArrayList<>();
        for (int i = 0; i < arr.size(); i++) {
            String where = name + " $.rows[" + i + "]";
            if (!arr.get(i).isJsonObject()) {
                throw new IllegalArgumentException(where + ": object expected");
            }
            JsonObject r = arr.get(i).getAsJsonObject();
            Json.requireOnly(r, ROW, where);
            rows.add(new RawQuote(
                    Json.requireString(r, "row_id", where),
                    Json.optString(r, "symbol", where),
                    Json.optString(r, "name", where),
                    Json.optString(r, "price", where),
                    Json.optString(r, "currency", where),
                    Json.optString(r, "change", where),
                    Json.optString(r, "change_percent", where),
                    Json.optString(r, "direction", where),
                    new SourceRef(name, "$.rows[" + i + "]")));
        }
        List<String> assumptions = new ArrayList<>();
        JsonElement assumedEl = o.get("assumptions");
        if (assumedEl != null) {
            if (!assumedEl.isJsonArray()) {
                throw new IllegalArgumentException(name + ": 'assumptions' must be an array of strings");
            }
            for (JsonElement a : assumedEl.getAsJsonArray()) {
                if (!a.isJsonPrimitive() || !a.getAsJsonPrimitive().isString()) {
                    throw new IllegalArgumentException(name + ": 'assumptions' must be an array of strings");
                }
                assumptions.add(a.getAsString());
            }
        }
        return new MarketSnapshot(
                Json.requireString(o, "snapshot_id", name),
                kind,
                Json.requireString(o, "meta_row_id", name),
                Json.requireString(o, "locale", name),
                Json.optString(o, "as_of", name),
                rows,
                new SourceRef(name, "$"),
                assumptions);
    }
}
