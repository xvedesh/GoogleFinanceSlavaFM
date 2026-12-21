package com.portfolio.dq.io;

import com.portfolio.dq.model.MarketSnapshot;
import com.portfolio.dq.model.SourceKind;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SnapshotAndCaseLoaderTest {

    private static final Path ROOT = CaseLoader.fixturesRoot();

    @Test
    void feedNumbersStayExact() {
        MarketSnapshot feed = SnapshotJsonReader.read(ROOT.resolve("cases/stale-mismatch-2026-12-04/feed.json"));
        assertEquals(SourceKind.JSON_FEED, feed.kind());
        assertEquals("1198.40", feed.rows().get(0).price(), "trailing zero kept: no double round-trip");
        assertEquals("-2.11", feed.rows().get(3).changePercent());
        assertEquals("feed.json#$.rows[3]", feed.rows().get(3).source().toString());
    }

    @Test
    void goldenCaptureRoundTripsThroughTheWriter() {
        Path p = ROOT.resolve("cases/fresh-de-DE-2026-12-18/ui-capture.json");
        MarketSnapshot s = SnapshotJsonReader.read(p);
        String json = SnapshotJsonWriter.toJson(s, "snapshot.html", "com.readers.GoogleFinanceSnapshotReader");
        assertTrue(json.contains("\"price\": \"1.234,50 \u20AC\""), json);
        assertNull(s.rows().get(0).currency());
    }

    @Test
    void strictSchema(@TempDir Path dir) throws Exception {
        assertSnapshotError(dir, "{\"snapshot_id\":\"X\",\"kind\":\"JSON_FEED\",\"meta_row_id\":\"X-00\",\"locale\":\"und\",\"rows\":[]}",
                "must declare \"synthetic\": true");
        assertSnapshotError(dir, "{\"synthetic\":true,\"snapshot_id\":\"X\",\"kind\":\"JSON_FEED\",\"meta_row_id\":\"X-00\","
                + "\"locale\":\"und\",\"rows\":[],\"recommendation\":\"buy\"}", "unknown field(s) [recommendation]");
        assertSnapshotError(dir, "{\"synthetic\":true,\"snapshot_id\":\"X\",\"kind\":\"SCRAPED\",\"meta_row_id\":\"X-00\","
                + "\"locale\":\"und\",\"rows\":[]}", "unknown kind 'SCRAPED'");
        assertSnapshotError(dir, "{\"synthetic\":true,\"snapshot_id\":\"X\",\"kind\":\"JSON_FEED\",\"meta_row_id\":\"X-00\","
                + "\"locale\":\"und\",\"rows\":[{\"row_id\":\"R1\",\"target_price\":5}]}", "unknown field(s) [target_price]");
        assertSnapshotError(dir, "{\"synthetic\":true,\"snapshot_id\":\"X\",\"kind\":\"JSON_FEED\",\"meta_row_id\":\"X-00\","
                + "\"locale\":\"und\"}", "'rows' array is required");
        assertSnapshotError(dir, "{\"synthetic\":true,\"snapshot_id\":\"X\",\"kind\":\"JSON_FEED\",\"meta_row_id\":\"X-00\","
                + "\"locale\":\"und\",\"rows\":[{\"row_id\":\"R1\",\"price\":{\"v\":1}}]}", "must be a string or number");
        assertSnapshotError(dir, "[]", "top-level JSON object expected");
    }

    private static void assertSnapshotError(Path dir, String json, String expected) throws Exception {
        Path f = Files.createTempFile(dir, "snap", ".json");
        Files.write(f, json.getBytes(StandardCharsets.UTF_8));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> SnapshotJsonReader.read(f));
        assertTrue(e.getMessage().contains(expected), () -> "'" + e.getMessage() + "' should contain '" + expected + "'");
    }

    @Test
    void loadsAllVersionedCasesWithLabels() {
        List<CaseFixture> cases = CaseLoader.loadAll(ROOT);
        assertEquals(List.of("fresh-2026-12-18", "fresh-de-DE-2026-12-18", "missing-data-2026-12-18",
                "sign-error-2026-12-18", "stale-mismatch-2026-12-04"),
                cases.stream().map(CaseFixture::caseId).collect(Collectors.toList()));
        CaseFixture fresh = CaseLoader.load(ROOT, "fresh-2026-12-18");
        assertTrue(fresh.watchlistPath().toString().endsWith("watchlist-synthetic.xlsx"));
        assertTrue(Files.isRegularFile(fresh.uiHtml()));
        assertEquals("PASS", fresh.labels().expectedVerdict());
        assertEquals(3, fresh.policy().maxAgeDays());
        assertNull(CaseLoader.load(ROOT, "missing-data-2026-12-18").feed());
    }

    @Test
    void caseFolderMustMatchCaseId(@TempDir Path dir) throws Exception {
        Path caseDir = Files.createDirectories(dir.resolve("cases").resolve("renamed"));
        Path src = ROOT.resolve("cases/fresh-2026-12-18/case.json");
        Files.write(caseDir.resolve("case.json"), Files.readAllBytes(src));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> CaseLoader.load(caseDir));
        assertTrue(e.getMessage().contains("must equal its folder name"), e.getMessage());
    }
}
