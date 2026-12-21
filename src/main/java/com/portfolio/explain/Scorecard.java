package com.portfolio.explain;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.portfolio.dq.io.CaseFixture;
import com.portfolio.dq.io.CaseLoader;
import com.portfolio.dq.validate.ValidationReport;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Runs the whole offline evaluation: data-quality verdicts per case against their labels, every labelled replay
 * explanation through the verifier, and the deterministic template baseline. Structured exactness and evidence
 * support are measured first; rubric scoring is advisory and not run.
 */
public final class Scorecard {

    public static final String RUBRIC_STATUS = "advisory LLM rubric scoring: not run (no live judge; deterministic checks are the gate)";

    public static final class CaseRow {
        final String caseId;
        final String expectedVerdict;
        final String actualVerdict;
        final List<String> expectedCodes;
        final List<String> actualCodes;

        CaseRow(String caseId, String expectedVerdict, String actualVerdict, List<String> expectedCodes, List<String> actualCodes) {
            this.caseId = caseId;
            this.expectedVerdict = expectedVerdict;
            this.actualVerdict = actualVerdict;
            this.expectedCodes = expectedCodes;
            this.actualCodes = actualCodes;
        }

        public String caseId() { return caseId; }
        public String actualVerdict() { return actualVerdict; }
        public List<String> actualCodes() { return actualCodes; }

        public boolean matches() {
            return expectedVerdict.equals(actualVerdict) && expectedCodes.equals(actualCodes);
        }
    }

    public static final class ExplanationRow {
        final String file;
        final String caseId;
        final String explanationClass;
        final String expectedDecision;
        final List<String> expectedReasons;
        final VerificationResult result;
        final String provenance;

        ExplanationRow(String file, String caseId, String explanationClass, String expectedDecision,
                       List<String> expectedReasons, VerificationResult result, String provenance) {
            this.file = file;
            this.caseId = caseId;
            this.explanationClass = explanationClass;
            this.expectedDecision = expectedDecision;
            this.expectedReasons = expectedReasons;
            this.result = result;
            this.provenance = provenance;
        }

        public String file() { return file; }
        public String explanationClass() { return explanationClass; }
        public VerificationResult result() { return result; }

        public boolean matches() {
            return expectedDecision.equals(result.decision().name()) && expectedReasons.equals(result.reasonCodes());
        }
    }

    private final String dataset;
    private final String labelledBy;
    private final List<CaseRow> cases;
    private final List<ExplanationRow> replay;
    private final List<ExplanationRow> template;
    private final String liveLaneStatus;

    private Scorecard(String dataset, String labelledBy, List<CaseRow> cases, List<ExplanationRow> replay,
                      List<ExplanationRow> template, String liveLaneStatus) {
        this.dataset = dataset;
        this.labelledBy = labelledBy;
        this.cases = cases;
        this.replay = replay;
        this.template = template;
        this.liveLaneStatus = liveLaneStatus;
    }

    public static Scorecard run(Path fixturesRoot, LiveLaneConfig live) {
        Map<String, ValidationReport> reports = new LinkedHashMap<>();
        List<CaseRow> cases = new ArrayList<>();
        for (CaseFixture c : CaseLoader.loadAll(fixturesRoot)) {
            ValidationReport r = c.validate();
            reports.put(c.caseId(), r);
            cases.add(new CaseRow(c.caseId(), c.labels().expectedVerdict(), r.verdict().name(),
                    c.labels().expectedErrorCodes(), r.errorCodes()));
        }
        ExplanationVerifier verifier = new ExplanationVerifier();
        ExplanationDataset ds = ExplanationDataset.load(fixturesRoot);
        List<ExplanationRow> replay = new ArrayList<>();
        for (ExplanationDataset.Entry e : ds.entries()) {
            ValidationReport report = reports.get(e.caseId());
            if (report == null) {
                throw new IllegalArgumentException(e.file() + ": no case " + e.caseId());
            }
            VerificationResult result;
            String provenance;
            try {
                Explanation x = ExplanationJson.read(e.path());
                result = verifier.verify(report, x);
                provenance = x.provenance().producer() + (x.provenance().modelCall() ? " (live model call)" : " (replay, no model call)");
            } catch (ExplanationJson.SchemaException ex) {
                result = ExplanationVerifier.schemaInvalid(e.file(), e.caseId(), ex.getMessage());
                provenance = "unparseable";
            }
            replay.add(new ExplanationRow(e.file(), e.caseId(), e.explanationClass(), e.expectedDecision(),
                    e.expectedReasons(), result, provenance));
        }
        List<ExplanationRow> template = new ArrayList<>();
        TemplateExplainer explainer = new TemplateExplainer();
        for (ValidationReport r : reports.values()) {
            Explanation x = explainer.explain(r);
            template.add(new ExplanationRow(x.explanationId(), r.caseId(), "template-baseline",
                    VerificationResult.Decision.ACCEPTED.name(), List.of(), verifier.verify(r, x),
                    TemplateExplainer.PRODUCER + " (deterministic, no model call)"));
        }
        return new Scorecard(ds.dataset(), ds.labelledBy(), cases, replay, template, live.status());
    }

    public List<CaseRow> cases() { return cases; }
    public List<ExplanationRow> replay() { return replay; }
    public List<ExplanationRow> template() { return template; }
    public String liveLaneStatus() { return liveLaneStatus; }

    public long casesMatching() { return cases.stream().filter(CaseRow::matches).count(); }
    public long replayMatching() { return replay.stream().filter(ExplanationRow::matches).count(); }
    public long templateAccepted() { return template.stream().filter(ExplanationRow::matches).count(); }

    public boolean allMatch() {
        return casesMatching() == cases.size() && replayMatching() == replay.size() && templateAccepted() == template.size();
    }

    public String toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("scorecard", "grounded-portfolio-dq/v1");
        o.addProperty("dataset", "fixtures/portfolio-dq/v1 (synthetic)");
        o.addProperty("explanation_dataset", dataset);
        o.addProperty("labels_provenance", labelledBy);
        o.addProperty("execution", "local, offline, replay fixtures; no model call");
        o.addProperty("live_llm_lane", liveLaneStatus);
        o.addProperty("rubric_scoring", RUBRIC_STATUS);
        JsonObject totals = new JsonObject();
        totals.addProperty("cases_matching_labels", casesMatching() + "/" + cases.size());
        totals.addProperty("replay_decisions_matching_labels", replayMatching() + "/" + replay.size());
        totals.addProperty("template_baseline_accepted", templateAccepted() + "/" + template.size());
        o.add("totals", totals);
        JsonArray ca = new JsonArray();
        for (CaseRow c : cases) {
            JsonObject j = new JsonObject();
            j.addProperty("case_id", c.caseId);
            j.addProperty("expected_verdict", c.expectedVerdict);
            j.addProperty("verdict", c.actualVerdict);
            j.add("expected_error_codes", strings(c.expectedCodes));
            j.add("error_codes", strings(c.actualCodes));
            j.addProperty("matches_label", c.matches());
            ca.add(j);
        }
        o.add("cases", ca);
        o.add("replay_explanations", rows(replay));
        o.add("template_baseline", rows(template));
        Gson gson = new GsonBuilder().setPrettyPrinting().serializeNulls().disableHtmlEscaping().create();
        return gson.toJson(o) + "\n";
    }

    private static JsonArray rows(List<ExplanationRow> rows) {
        JsonArray a = new JsonArray();
        for (ExplanationRow r : rows) {
            VerificationResult.Metrics m = r.result.metrics();
            JsonObject j = new JsonObject();
            j.addProperty("explanation", r.file);
            j.addProperty("case_id", r.caseId);
            j.addProperty("class", r.explanationClass);
            j.addProperty("provenance", r.provenance);
            j.addProperty("expected_decision", r.expectedDecision);
            j.addProperty("decision", r.result.decision().name());
            j.add("expected_reasons", strings(r.expectedReasons));
            j.add("reasons", strings(r.result.reasonCodes()));
            j.addProperty("matches_label", r.matches());
            j.addProperty("structured_exactness", m.structuredExactness());
            j.addProperty("evidence_support", m.evidenceSupport());
            j.addProperty("finding_coverage", m.findingCoverage());
            j.addProperty("policy_hits", m.policyHits());
            JsonArray details = new JsonArray();
            for (VerificationResult.Reason reason : r.result.reasons()) {
                details.add(reason.toString());
            }
            j.add("reason_details", details);
            a.add(j);
        }
        return a;
    }

    private static JsonArray strings(List<String> values) {
        JsonArray a = new JsonArray();
        values.forEach(a::add);
        return a;
    }

    public String toMarkdown() {
        StringBuilder s = new StringBuilder();
        s.append("# Grounded portfolio data-quality scorecard\n\n");
        s.append("Local offline run over synthetic fixtures `fixtures/portfolio-dq/v1`; explanations are replay fixtures (no model call).\n\n");
        s.append("- Labels: ").append(labelledBy).append('\n');
        s.append("- Live LLM lane: ").append(liveLaneStatus).append('\n');
        s.append("- Rubric: ").append(RUBRIC_STATUS).append("\n\n");
        s.append("## Data-quality verdicts (").append(casesMatching()).append('/').append(cases.size()).append(" match labels)\n\n");
        s.append("| Case | Verdict | Error codes | Matches label |\n|---|---|---|---|\n");
        for (CaseRow c : cases) {
            s.append("| ").append(c.caseId).append(" | ").append(c.actualVerdict).append(" | ")
                    .append(c.actualCodes.isEmpty() ? "—" : String.join(", ", c.actualCodes)).append(" | ")
                    .append(c.matches() ? "yes" : "**NO**").append(" |\n");
        }
        s.append("\n## Replay explanations (").append(replayMatching()).append('/').append(replay.size())
                .append(" decisions match labels)\n\n");
        table(s, replay);
        s.append("\n## Deterministic template baseline (").append(templateAccepted()).append('/').append(template.size())
                .append(" accepted)\n\n");
        table(s, template);
        return s.toString();
    }

    private static void table(StringBuilder s, List<ExplanationRow> rows) {
        s.append("| Explanation | Class | Decision | Reasons | Exactness | Support | Coverage | Policy hits | Matches label |\n");
        s.append("|---|---|---|---|---|---|---|---|---|\n");
        for (ExplanationRow r : rows) {
            VerificationResult.Metrics m = r.result.metrics();
            s.append("| ").append(r.file).append(" | ").append(r.explanationClass).append(" | ").append(r.result.decision())
                    .append(" | ").append(r.result.reasonCodes().isEmpty() ? "—" : String.join(", ", r.result.reasonCodes()))
                    .append(" | ").append(pct(m.structuredExactness())).append(" | ").append(pct(m.evidenceSupport()))
                    .append(" | ").append(pct(m.findingCoverage())).append(" | ").append(m.policyHits())
                    .append(" | ").append(r.matches() ? "yes" : "**NO**").append(" |\n");
        }
    }

    static String pct(Double d) {
        return d == null ? "n/a" : String.format(Locale.ROOT, "%.2f", d);
    }

    public void write(Path dir) {
        try {
            Files.createDirectories(dir);
            Files.write(dir.resolve("scorecard.json"), toJson().getBytes(StandardCharsets.UTF_8));
            Files.write(dir.resolve("scorecard.md"), toMarkdown().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write scorecard to " + dir, e);
        }
    }
}
