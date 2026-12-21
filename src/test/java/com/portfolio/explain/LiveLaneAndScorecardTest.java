package com.portfolio.explain;

import com.portfolio.demo.DemoMain;
import com.portfolio.dq.io.CaseLoader;
import com.portfolio.dq.validate.ValidationReport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LiveLaneAndScorecardTest {

    private static final Path ROOT = CaseLoader.fixturesRoot();

    @Test
    void liveLaneIsOffByDefaultAndNeverTouchesCredentials() {
        Map<String, String> env = new HashMap<>();
        env.put("OPENAI_API_KEY", "placeholder-value-not-a-key");
        LiveLaneConfig off = LiveLaneConfig.from(env);
        assertEquals(LiveLaneConfig.NOT_RUN, off.status());
        assertFalse(off.enabled());

        env.put("AI_EVAL_LIVE", "1");
        env.put("AI_EVAL_MAX_CALLS", "500");
        LiveLaneConfig incomplete = LiveLaneConfig.from(env);
        assertTrue(incomplete.status().startsWith("blocked: "), incomplete.status());
        assertTrue(incomplete.status().contains("AI_EVAL_MAX_CALLS must be between 1 and 50"));
        assertTrue(incomplete.status().contains("AI_EVAL_MODEL (exact model id) is not set"));

        env.put("AI_EVAL_PROVIDER", "example-provider");
        env.put("AI_EVAL_MODEL", "example-model-id");
        env.put("AI_EVAL_MAX_CALLS", "5");
        env.put("AI_EVAL_MAX_TOKENS", "800");
        LiveLaneConfig configured = LiveLaneConfig.from(env);
        assertTrue(configured.status().contains("not executed: no model client is bundled"), configured.status());
        for (LiveLaneConfig c : new LiveLaneConfig[]{off, incomplete, configured}) {
            assertFalse(c.status().contains("placeholder-value"), "a key value never appears in status");
        }
    }

    @Test
    void promptCarriesEvidenceAndRulesButNoLabels() {
        ValidationReport report = CaseLoader.load(ROOT, "stale-mismatch-2026-12-04").validate();
        EvidenceIndex index = EvidenceIndex.from(report);
        String prompt = new ExplanationPromptBuilder().build(report, index);
        for (String rowId : index.rowIds()) {
            assertTrue(prompt.contains("- " + rowId + " ("), "prompt lists row " + rowId);
        }
        assertTrue(prompt.contains("change_percent=-2.11"));
        assertTrue(prompt.contains("No investment advice"));
        assertTrue(prompt.contains("put its marker [ROW_ID.field] right after it"), "v2 marker rule");
        assertTrue(prompt.contains(Explanation.SCHEMA_VERSION));
        assertTrue(prompt.contains("set status ABSTAIN"));
        for (String label : new String[]{"expected_verdict", "expected_error_codes", "labelled_by", "expected_decision",
                "sentinel"}) {
            assertFalse(prompt.contains(label), "prompt must not leak labels: " + label);
        }
    }

    @Test
    void scorecardMatchesEveryLabelAndIsWritten(@TempDir Path dir) throws Exception {
        Scorecard card = Scorecard.run(ROOT, LiveLaneConfig.from(new HashMap<>()));
        assertTrue(card.allMatch(), card::toMarkdown);
        assertEquals(5, card.cases().size());
        assertEquals(11, card.replay().size());
        assertEquals(5, card.template().size());
        assertEquals(82, card.review().size(), "post-review probe set");
        assertEquals(48, card.reviewByClass("review-false-accept")[1]);
        assertEquals(6, card.reviewByClass("review-known-gap")[1], "known gaps stay visible");
        card.write(dir);
        String json = new String(Files.readAllBytes(dir.resolve("scorecard.json")), StandardCharsets.UTF_8);
        assertTrue(json.contains("\"replay_decisions_matching_labels\": \"11/11\""), json);
        assertTrue(json.contains("\"review_probe_decisions_matching_labels\": \"82/82\""), json);
        assertTrue(json.contains("\"live_llm_lane\": \"" + LiveLaneConfig.NOT_RUN + "\""));
        String md = new String(Files.readAllBytes(dir.resolve("scorecard.md")), StandardCharsets.UTF_8);
        assertTrue(md.contains("| stale-mismatch-2026-12-04/sentinel-sign-flip.json | sentinel-sign-flip | REJECTED | "
                + "EVIDENCE_VALUE_MISMATCH, TEXT_SIGN_CONFLICT |"), md);
        assertTrue(md.contains("## Post-review probes (added after review; separate set; 82/82 decisions match labels)"), md);
        assertTrue(md.contains("not a robustness measure"), md);
    }

    @Test
    void demoShowsFreshAndStaleCasesAndTheRejectedSentinel(@TempDir Path dir) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        boolean ok = DemoMain.run(ROOT, dir, LiveLaneConfig.from(new HashMap<>()), new PrintStream(bytes, true, StandardCharsets.UTF_8));
        String out = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        assertTrue(ok, out);
        assertTrue(out.contains("fresh-2026-12-18             PASS  no findings"), out);
        assertTrue(out.contains("stale-mismatch-2026-12-04    FAIL  3 finding(s)"), out);
        assertTrue(out.contains("C3: FD-S-04.change_percent cited 2.11, evidence -2.11"), out);
        assertTrue(out.contains("[2b] Post-review probes"), out);
        assertTrue(out.contains("review probes matching labels: 82/82"), out);
        assertTrue(out.contains("RESULT: all demo expectations met"), out);
        assertTrue(Files.isRegularFile(dir.resolve("scorecard.md")));
    }
}
