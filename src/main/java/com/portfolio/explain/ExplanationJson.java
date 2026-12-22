package com.portfolio.explain;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.portfolio.dq.io.Json;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Strict reader/writer for {@link Explanation}. Unknown fields are rejected anywhere in the document, so an
 * explanation cannot smuggle in e.g. a "verdict", "recommendation" or "price_target" field.
 */
public final class ExplanationJson {

    /** Thrown for any schema violation; the verifier reports it as SCHEMA_INVALID. */
    public static final class SchemaException extends IllegalArgumentException {
        public SchemaException(String message) {
            super(message);
        }
    }

    private static final Set<String> TOP = Set.of("schema_version", "explanation_id", "case_id", "status",
            "abstain_reason", "summary", "claims", "missing_evidence", "provenance");
    private static final Set<String> CLAIM = Set.of("claim_id", "about", "text", "citations");
    private static final Set<String> CITATION = Set.of("row_id", "field", "value");
    private static final Set<String> FIELD_REF = Set.of("row_id", "field");
    private static final Set<String> PROVENANCE = Set.of("producer", "authored_by", "authored_on", "model_call", "note");

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().serializeNulls().disableHtmlEscaping().create();

    private ExplanationJson() {
    }

    public static Explanation read(Path file) {
        try {
            return parse(new String(Files.readAllBytes(file), StandardCharsets.UTF_8), file.getFileName().toString());
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + file, e);
        }
    }

    public static Explanation parse(String json, String where) {
        try {
            JsonElement root = JsonParser.parseString(json);
            if (!root.isJsonObject()) {
                throw new SchemaException(where + ": top-level JSON object expected");
            }
            return fromObject(root.getAsJsonObject(), where);
        } catch (JsonParseException e) {
            throw new SchemaException(where + ": not valid JSON (" + e.getMessage() + ")");
        } catch (SchemaException e) {
            throw e;
        } catch (IllegalArgumentException e) {
            throw new SchemaException(e.getMessage());
        }
    }

    private static Explanation fromObject(JsonObject o, String where) {
        Json.requireOnly(o, TOP, where);
        String schema = Json.requireString(o, "schema_version", where);
        if (!Explanation.SCHEMA_VERSION.equals(schema) && !ExplanationVerifier.RETIRED_SCHEMA.equals(schema)) {
            throw new SchemaException(where + ": schema_version must be " + Explanation.SCHEMA_VERSION + " (was " + schema + ")");
        }
        String statusText = Json.requireString(o, "status", where);
        Explanation.Status status;
        try {
            status = Explanation.Status.valueOf(statusText);
        } catch (IllegalArgumentException e) {
            throw new SchemaException(where + ": status must be EXPLAINED or ABSTAIN (was " + statusText + ")");
        }
        List<Explanation.Claim> claims = new ArrayList<>();
        JsonArray claimArray = array(o, "claims", where, true);
        for (int i = 0; i < claimArray.size(); i++) {
            String w = where + " claims[" + i + "]";
            JsonObject c = object(claimArray.get(i), w);
            Json.requireOnly(c, CLAIM, w);
            List<Explanation.Citation> citations = new ArrayList<>();
            JsonArray citationArray = array(c, "citations", w, true);
            for (int j = 0; j < citationArray.size(); j++) {
                String wc = w + " citations[" + j + "]";
                JsonObject ci = object(citationArray.get(j), wc);
                Json.requireOnly(ci, CITATION, wc);
                if (!ci.has("value")) {
                    throw new SchemaException(wc + ": field 'value' is required (use null to cite a missing value)");
                }
                citations.add(new Explanation.Citation(Json.requireString(ci, "row_id", wc),
                        Json.requireString(ci, "field", wc), Json.optString(ci, "value", wc)));
            }
            claims.add(new Explanation.Claim(Json.requireString(c, "claim_id", w), Json.requireString(c, "about", w),
                    Json.requireString(c, "text", w), citations));
        }
        List<Explanation.FieldRef> missing = new ArrayList<>();
        JsonArray missingArray = array(o, "missing_evidence", where, false);
        for (int i = 0; i < missingArray.size(); i++) {
            String w = where + " missing_evidence[" + i + "]";
            JsonObject m = object(missingArray.get(i), w);
            Json.requireOnly(m, FIELD_REF, w);
            missing.add(new Explanation.FieldRef(Json.requireString(m, "row_id", w), Json.requireString(m, "field", w)));
        }
        JsonObject p = object(o.get("provenance"), where + " provenance");
        Json.requireOnly(p, PROVENANCE, where + " provenance");
        JsonElement modelCall = p.get("model_call");
        if (modelCall == null || !modelCall.isJsonPrimitive() || !modelCall.getAsJsonPrimitive().isBoolean()) {
            throw new SchemaException(where + " provenance: model_call (boolean) is required");
        }
        Explanation.Provenance provenance = new Explanation.Provenance(
                Json.requireString(p, "producer", where + " provenance"),
                Json.requireString(p, "authored_by", where + " provenance"),
                Json.requireString(p, "authored_on", where + " provenance"),
                modelCall.getAsBoolean(), Json.optString(p, "note", where + " provenance"));
        return new Explanation(schema, Json.requireString(o, "explanation_id", where), Json.requireString(o, "case_id", where),
                status, Json.optString(o, "abstain_reason", where), Json.requireString(o, "summary", where), claims, missing,
                provenance);
    }

    private static JsonArray array(JsonObject o, String field, String where, boolean required) {
        JsonElement e = o.get(field);
        if (e == null || e.isJsonNull()) {
            if (required) {
                throw new SchemaException(where + ": '" + field + "' array is required");
            }
            return new JsonArray();
        }
        if (!e.isJsonArray()) {
            throw new SchemaException(where + ": '" + field + "' must be an array");
        }
        return e.getAsJsonArray();
    }

    private static JsonObject object(JsonElement e, String where) {
        if (e == null || !e.isJsonObject()) {
            throw new SchemaException(where + ": JSON object expected");
        }
        return e.getAsJsonObject();
    }

    public static String toJson(Explanation e) {
        JsonObject o = new JsonObject();
        o.addProperty("schema_version", e.schemaVersion());
        o.addProperty("explanation_id", e.explanationId());
        o.addProperty("case_id", e.caseId());
        o.addProperty("status", e.status().name());
        o.add("abstain_reason", e.abstainReason() == null ? JsonNull.INSTANCE : GSON.toJsonTree(e.abstainReason()));
        o.addProperty("summary", e.summary());
        JsonArray claims = new JsonArray();
        for (Explanation.Claim c : e.claims()) {
            JsonObject co = new JsonObject();
            co.addProperty("claim_id", c.claimId());
            co.addProperty("about", c.about());
            co.addProperty("text", c.text());
            JsonArray cits = new JsonArray();
            for (Explanation.Citation ci : c.citations()) {
                JsonObject cio = new JsonObject();
                cio.addProperty("row_id", ci.rowId());
                cio.addProperty("field", ci.field());
                cio.add("value", ci.value() == null ? JsonNull.INSTANCE : GSON.toJsonTree(ci.value()));
                cits.add(cio);
            }
            co.add("citations", cits);
            claims.add(co);
        }
        o.add("claims", claims);
        JsonArray missing = new JsonArray();
        for (Explanation.FieldRef m : e.missingEvidence()) {
            JsonObject mo = new JsonObject();
            mo.addProperty("row_id", m.rowId());
            mo.addProperty("field", m.field());
            missing.add(mo);
        }
        o.add("missing_evidence", missing);
        JsonObject p = new JsonObject();
        p.addProperty("producer", e.provenance().producer());
        p.addProperty("authored_by", e.provenance().authoredBy());
        p.addProperty("authored_on", e.provenance().authoredOn());
        p.addProperty("model_call", e.provenance().modelCall());
        p.add("note", e.provenance().note() == null ? JsonNull.INSTANCE : GSON.toJsonTree(e.provenance().note()));
        o.add("provenance", p);
        return GSON.toJson(o) + "\n";
    }
}
