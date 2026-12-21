package com.portfolio.demo;

import com.portfolio.dq.io.CaseLoader;
import com.portfolio.dq.validate.Finding;
import com.portfolio.explain.LiveLaneConfig;
import com.portfolio.explain.Scorecard;
import com.portfolio.explain.VerificationResult;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * Offline demo: one fresh and one stale/mismatched snapshot through the deterministic data gate, then the labelled
 * replay explanations through the evidence verifier (including the sentinel numeric errors), then the scorecard.
 * <pre>mvn -q compile exec:java -Dexec.mainClass=com.portfolio.demo.DemoMain</pre>
 * Fails (non-zero exit) when any verdict or explanation decision differs from its label.
 */
public final class DemoMain {

    static final String FRESH = "fresh-2026-12-18";
    static final String STALE = "stale-mismatch-2026-12-04";

    private DemoMain() {
    }

    public static void main(String[] args) {
        Path root = CaseLoader.fixturesRoot();
        Path out = Paths.get("target", "demo");
        for (int i = 0; i + 1 < args.length; i += 2) {
            if ("--fixtures".equals(args[i])) {
                root = Paths.get(args[i + 1]);
            } else if ("--out".equals(args[i])) {
                out = Paths.get(args[i + 1]);
            }
        }
        PrintStream ps = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        if (!run(root, out, LiveLaneConfig.fromProcessEnvironment(), ps)) {
            throw new IllegalStateException("DEMO FAILED: a verdict or explanation decision differs from its label (see above)");
        }
    }

    /** @return true when every verdict and explanation decision matches its label */
    public static boolean run(Path root, Path out, LiveLaneConfig live, PrintStream ps) {
        Scorecard card = Scorecard.run(root, live);
        ps.println("=== Grounded Portfolio Data Quality: offline demo ===");
        ps.println("Data: synthetic fixtures " + root.toString().replace('\\', '/') + " | explanations: replay fixtures, no model call | run: local");
        ps.println();
        ps.println("[1] Data-quality gate (deterministic validator)");
        for (Scorecard.CaseRow c : card.cases()) {
            if (!c.caseId().equals(FRESH) && !c.caseId().equals(STALE)) {
                continue;
            }
            List<Finding> findings = CaseLoader.load(root, c.caseId()).validate().findings();
            ps.printf("  %-28s %s  %s%n", c.caseId(), c.actualVerdict(),
                    findings.isEmpty() ? "no findings" : findings.size() + " finding(s)");
            for (Finding f : findings) {
                ps.println("    " + f.oneLine());
            }
        }
        StringBuilder others = new StringBuilder();
        for (Scorecard.CaseRow c : card.cases()) {
            if (!c.caseId().equals(FRESH) && !c.caseId().equals(STALE)) {
                others.append(others.length() == 0 ? "" : "; ").append(c.caseId()).append(' ').append(c.actualVerdict())
                        .append(c.actualCodes().isEmpty() ? "" : " " + c.actualCodes());
            }
        }
        ps.println("  other cases: " + others);
        ps.println("  verdicts matching labels: " + card.casesMatching() + "/" + card.cases().size());
        ps.println();
        ps.println("[2] Explanation gate (advisory: it can reject an explanation, never change a verdict)");
        for (Scorecard.ExplanationRow r : card.replay()) {
            VerificationResult res = r.result();
            VerificationResult.Metrics m = res.metrics();
            ps.printf("  %-54s %-8s %s%n", r.file(), res.decision(),
                    res.reasonCodes().isEmpty()
                            ? "exactness " + fmt(m.structuredExactness()) + "  support " + fmt(m.evidenceSupport())
                            + "  coverage " + fmt(m.findingCoverage())
                            : String.join(", ", res.reasonCodes()));
            if (!res.reasons().isEmpty()) {
                VerificationResult.Reason first = res.reasons().get(0);
                ps.println("      " + (first.claimId() == null ? "" : first.claimId() + ": ") + first.detail());
            }
        }
        ps.println("  decisions matching labels: " + card.replayMatching() + "/" + card.replay().size()
                + " | deterministic template baseline accepted: " + card.templateAccepted() + "/" + card.template().size());
        ps.println("  verdict of " + STALE + " after the explanation checks: "
                + CaseLoader.load(root, STALE).validate().verdict() + " (unchanged)");
        ps.println();
        ps.println("[3] Live LLM lane: " + card.liveLaneStatus());
        ps.println("    " + Scorecard.RUBRIC_STATUS);
        card.write(out);
        ps.println("Artifacts: " + out.resolve("scorecard.json").toString().replace('\\', '/') + ", "
                + out.resolve("scorecard.md").toString().replace('\\', '/'));
        boolean ok = card.allMatch();
        ps.println(ok ? "RESULT: all demo expectations met" : "RESULT: FAILED, a result differs from its label");
        return ok;
    }

    private static String fmt(Double d) {
        return d == null ? "n/a" : String.format(java.util.Locale.ROOT, "%.2f", d);
    }
}
