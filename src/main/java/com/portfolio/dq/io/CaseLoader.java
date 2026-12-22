package com.portfolio.dq.io;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.portfolio.dq.model.MarketSnapshot;
import com.portfolio.dq.model.WatchlistRow;
import com.portfolio.dq.validate.ValidationPolicy;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Loads versioned cases from {@code <fixtures root>/cases/<case-id>/case.json}. */
public final class CaseLoader {

    /** Default dataset location, overridable with -Dgf.fixtures.root=... */
    public static final String DEFAULT_ROOT = "fixtures/portfolio-dq/v1";

    private static final Set<String> TOP = Set.of("case_id", "title", "synthetic", "watchlist", "ui_capture",
            "ui_html", "feed", "policy", "labels");
    private static final Set<String> WATCHLIST = Set.of("path", "sheet");
    private static final Set<String> POLICY = Set.of("row_id", "reference_date", "max_age_days", "price_tolerance",
            "percent_tolerance", "require_all_expected");
    private static final Set<String> LABELS = Set.of("expected_verdict", "expected_error_codes", "labelled_by", "note");

    private CaseLoader() {
    }

    public static Path fixturesRoot() {
        return Paths.get(System.getProperty("gf.fixtures.root", DEFAULT_ROOT));
    }

    public static List<Path> caseDirs(Path root) {
        Path cases = root.resolve("cases");
        try (Stream<Path> s = Files.list(cases)) {
            return s.filter(p -> Files.isRegularFile(p.resolve("case.json"))).sorted().collect(Collectors.toList());
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list cases in " + cases, e);
        }
    }

    public static List<CaseFixture> loadAll(Path root) {
        List<CaseFixture> out = new ArrayList<>();
        for (Path dir : caseDirs(root)) {
            out.add(load(dir));
        }
        return out;
    }

    public static CaseFixture load(Path root, String caseId) {
        return load(root.resolve("cases").resolve(caseId));
    }

    public static CaseFixture load(Path caseDir) {
        Path file = caseDir.resolve("case.json");
        String where = caseDir.getFileName() + "/case.json";
        JsonObject o = Json.readObject(file);
        Json.requireOnly(o, TOP, where);
        if (!Json.optBoolean(o, "synthetic", false, where)) {
            throw new IllegalArgumentException(where + ": cases must declare \"synthetic\": true");
        }
        String caseId = Json.requireString(o, "case_id", where);
        if (!caseId.equals(caseDir.getFileName().toString())) {
            throw new IllegalArgumentException(where + ": case_id '" + caseId + "' must equal its folder name");
        }

        JsonObject wl = object(o, "watchlist", where);
        Json.requireOnly(wl, WATCHLIST, where + " watchlist");
        Path watchlistPath = caseDir.resolve(Json.requireString(wl, "path", where)).normalize();
        List<WatchlistRow> watchlist = loadWatchlist(watchlistPath, Json.optString(wl, "sheet", where));

        MarketSnapshot ui = SnapshotJsonReader.read(caseDir.resolve(Json.requireString(o, "ui_capture", where)));
        String html = Json.optString(o, "ui_html", where);
        String feedName = Json.optString(o, "feed", where);
        MarketSnapshot feed = feedName == null ? null : SnapshotJsonReader.read(caseDir.resolve(feedName));

        JsonObject p = object(o, "policy", where);
        Json.requireOnly(p, POLICY, where + " policy");
        ValidationPolicy policy = new ValidationPolicy(
                Json.requireString(p, "row_id", where),
                LocalDate.parse(Json.requireString(p, "reference_date", where)),
                Integer.parseInt(Json.requireString(p, "max_age_days", where)),
                new BigDecimal(Json.requireString(p, "price_tolerance", where)),
                new BigDecimal(Json.requireString(p, "percent_tolerance", where)),
                Json.optBoolean(p, "require_all_expected", true, where));

        JsonObject l = object(o, "labels", where);
        Json.requireOnly(l, LABELS, where + " labels");
        List<String> codes = new ArrayList<>();
        JsonElement codesEl = l.get("expected_error_codes");
        if (codesEl == null || !codesEl.isJsonArray()) {
            throw new IllegalArgumentException(where + ": labels.expected_error_codes array is required");
        }
        for (JsonElement e : (JsonArray) codesEl) {
            codes.add(e.getAsString());
        }
        CaseFixture.Labels labels = new CaseFixture.Labels(Json.requireString(l, "expected_verdict", where), codes);

        return new CaseFixture(caseId, Json.requireString(o, "title", where), caseDir, watchlistPath, watchlist, ui,
                html == null ? null : caseDir.resolve(html).normalize(), feed, policy, labels);
    }

    public static List<WatchlistRow> loadWatchlist(Path path, String sheet) {
        String lower = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (lower.endsWith(".csv")) {
            return WatchlistCsvReader.read(path);
        }
        if (lower.endsWith(".xlsx")) {
            return WatchlistExcelReader.read(path, sheet == null ? "Suggested" : sheet);
        }
        throw new IllegalArgumentException("Unsupported watchlist format: " + path.getFileName());
    }

    private static JsonObject object(JsonObject o, String field, String where) {
        JsonElement e = o.get(field);
        if (e == null || !e.isJsonObject()) {
            throw new IllegalArgumentException(where + ": object '" + field + "' is required");
        }
        return e.getAsJsonObject();
    }
}
