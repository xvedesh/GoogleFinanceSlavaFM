package com.portfolio.dq.io;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;

/** Strict JSON field access: unknown fields and wrong types are errors, numbers stay exact (BigDecimal). */
public final class Json {

    private Json() {
    }

    public static JsonObject readObject(Path file) {
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonElement e = JsonParser.parseReader(r);
            if (!e.isJsonObject()) {
                throw new IllegalArgumentException(file.getFileName() + ": top-level JSON object expected");
            }
            return e.getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + file, e);
        }
    }

    /** Rejects fields outside the allowed set (structure check: e.g. no "recommendation" field can sneak in). */
    public static void requireOnly(JsonObject o, Set<String> allowed, String where) {
        Set<String> unknown = new TreeSet<>(o.keySet());
        unknown.removeAll(allowed);
        if (!unknown.isEmpty()) {
            throw new IllegalArgumentException(where + ": unknown field(s) " + unknown + "; allowed " + new TreeSet<>(allowed));
        }
    }

    public static String requireString(JsonObject o, String field, String where) {
        String s = optString(o, field, where);
        if (s == null) {
            throw new IllegalArgumentException(where + ": field '" + field + "' is required");
        }
        return s;
    }

    /** String, or exact plain-string form of a number; null when absent or JSON null. */
    public static String optString(JsonObject o, String field, String where) {
        JsonElement e = o.get(field);
        if (e == null || e.isJsonNull()) {
            return null;
        }
        if (!e.isJsonPrimitive()) {
            throw new IllegalArgumentException(where + ": field '" + field + "' must be a string or number");
        }
        JsonPrimitive p = e.getAsJsonPrimitive();
        if (p.isNumber()) {
            return p.getAsBigDecimal().toPlainString();
        }
        if (p.isString()) {
            return p.getAsString();
        }
        throw new IllegalArgumentException(where + ": field '" + field + "' must be a string or number");
    }

    public static boolean optBoolean(JsonObject o, String field, boolean dflt, String where) {
        JsonElement e = o.get(field);
        if (e == null || e.isJsonNull()) {
            return dflt;
        }
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException(where + ": field '" + field + "' must be a boolean");
        }
        return e.getAsBoolean();
    }
}
