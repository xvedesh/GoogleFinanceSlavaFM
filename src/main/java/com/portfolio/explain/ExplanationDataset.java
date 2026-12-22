package com.portfolio.explain;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.portfolio.dq.io.Json;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * The labelled replay explanations under {@code <fixtures>/explanations/}: one folder per case, plus
 * {@code labels.json}. Labels are for tests and the scorecard only; the verifier never sees them.
 */
public final class ExplanationDataset {

    public static final class Entry {
        private final String file;
        private final String caseId;
        private final String explanationClass;
        private final String expectedDecision;
        private final List<String> expectedReasons;
        private final String description;
        private final Path path;

        Entry(String file, String caseId, String explanationClass, String expectedDecision, List<String> expectedReasons,
              String description, Path path) {
            this.file = file;
            this.caseId = caseId;
            this.explanationClass = explanationClass;
            this.expectedDecision = expectedDecision;
            this.expectedReasons = Collections.unmodifiableList(new ArrayList<>(expectedReasons));
            this.description = description;
            this.path = path;
        }

        public String file() { return file; }
        /** Taken from the folder name, so a label cannot point an explanation at a different case. */
        public String caseId() { return caseId; }
        public String explanationClass() { return explanationClass; }
        public String expectedDecision() { return expectedDecision; }
        public List<String> expectedReasons() { return expectedReasons; }
        public String description() { return description; }
        public Path path() { return path; }
    }

    private static final Set<String> TOP = Set.of("dataset", "synthetic", "labelled_by", "labelled_on", "note", "entries");
    private static final Set<String> ENTRY = Set.of("file", "class", "expected_decision", "expected_reasons", "description");

    private final String dataset;
    private final String labelledBy;
    private final List<Entry> entries;

    private ExplanationDataset(String dataset, String labelledBy, List<Entry> entries) {
        this.dataset = dataset;
        this.labelledBy = labelledBy;
        this.entries = Collections.unmodifiableList(entries);
    }

    /** Folder of the main labelled set. */
    public static final String MAIN = "explanations";
    /** Folder of the post-review probe set (added after review, kept apart from the main set). */
    public static final String REVIEW_PROBES = "explanations-review";

    public static ExplanationDataset load(Path fixturesRoot) {
        return load(fixturesRoot, MAIN);
    }

    public static ExplanationDataset load(Path fixturesRoot, String folder) {
        Path dir = fixturesRoot.resolve(folder);
        Path labelsFile = dir.resolve("labels.json");
        JsonObject o = Json.readObject(labelsFile);
        String where = folder + "/labels.json";
        Json.requireOnly(o, TOP, where);
        if (!Json.optBoolean(o, "synthetic", false, where)) {
            throw new IllegalArgumentException(where + ": must declare \"synthetic\": true");
        }
        JsonElement arr = o.get("entries");
        if (arr == null || !arr.isJsonArray()) {
            throw new IllegalArgumentException(where + ": 'entries' array is required");
        }
        List<Entry> entries = new ArrayList<>();
        JsonArray a = arr.getAsJsonArray();
        for (int i = 0; i < a.size(); i++) {
            String w = where + " entries[" + i + "]";
            if (!a.get(i).isJsonObject()) {
                throw new IllegalArgumentException(w + ": JSON object expected");
            }
            JsonObject e = a.get(i).getAsJsonObject();
            Json.requireOnly(e, ENTRY, w);
            String file = Json.requireString(e, "file", w);
            Path path = dir.resolve(file).normalize();
            if (!path.startsWith(dir) || !Files.isRegularFile(path)) {
                throw new IllegalArgumentException(w + ": no explanation file " + file);
            }
            String decision = Json.requireString(e, "expected_decision", w);
            VerificationResult.Decision.valueOf(decision);
            List<String> reasons = new ArrayList<>();
            JsonElement reasonArray = e.get("expected_reasons");
            if (reasonArray == null || !reasonArray.isJsonArray()) {
                throw new IllegalArgumentException(w + ": 'expected_reasons' array is required");
            }
            for (JsonElement r : reasonArray.getAsJsonArray()) {
                reasons.add(ReasonCode.valueOf(r.getAsString()).name());
            }
            Collections.sort(reasons);
            entries.add(new Entry(file, path.getParent().getFileName().toString(), Json.requireString(e, "class", w),
                    decision, reasons, Json.optString(e, "description", w), path));
        }
        return new ExplanationDataset(Json.requireString(o, "dataset", where), Json.requireString(o, "labelled_by", where),
                entries);
    }

    public String dataset() { return dataset; }
    public String labelledBy() { return labelledBy; }
    public List<Entry> entries() { return entries; }
}
