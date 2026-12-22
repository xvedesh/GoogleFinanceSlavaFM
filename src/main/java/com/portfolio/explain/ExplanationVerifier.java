package com.portfolio.explain;

import com.portfolio.dq.validate.Finding;
import com.portfolio.dq.validate.FindingCode;
import com.portfolio.dq.validate.Severity;
import com.portfolio.dq.validate.ValidationReport;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic evidence check for an advisory explanation (schema grounded-explanation/v2). It reads the
 * already-computed report and the explanation and returns ACCEPTED only when:
 * <ul>
 *   <li>every cited value equals the evidence (typed: numbers with sign, ISO dates, ISO currencies, tickers);</li>
 *   <li>every ticker, date, number and currency in the text is in a checkable form and carries an inline marker
 *       {@code [ROW.field]}; the stated value equals the marked evidence and is bound to the right ticker, source
 *       and field type, with the sign rules of {@link TextChecker};</li>
 *   <li>each claim states at least one marked fact of the finding it is about, cites no quote row of another
 *       ticker, and does not contradict the finding (for example "current" for a stale snapshot);</li>
 *   <li>every ERROR finding is covered by a claim;</li>
 *   <li>no text matches the advice and forecast deny-list ({@link AdvicePolicy});</li>
 *   <li>the explanation abstains exactly when a price or the as-of date is missing; an abstention states no values,
 *       direction words or outcome assertions, and an EXPLAINED document has no abstain_reason.</li>
 * </ul>
 * What this does not prove: that the text is a good explanation, or that wording outside these rules is true.
 * The report (and its verdict) is never modified.
 */
public final class ExplanationVerifier {

    /** The retired schema: its texts carried no markers, so a value could be attributed to the wrong row. */
    public static final String RETIRED_SCHEMA = "grounded-explanation/v1";

    private static final int CI = Pattern.CASE_INSENSITIVE;
    /** Words that describe an ERROR finding as fine, in a claim about it or in the summary of a failing report. */
    private static final Pattern CONTRADICTS_ERROR = Pattern.compile("\\b(agree(?:s|d)?|match(?:es|ed)?|consistent"
            + "|correct(?:ly)?|accurate|valid|fine|ok|okay|checked\\s+out|checks?\\s+out|no\\s+(?:issues?|problems?|errors?)"
            + "|nothing\\s+(?:else\\s+)?(?:wrong|missing)|everything\\s+else|all\\s+good|as\\s+expected|passed|passes)\\b", CI);
    /** Words that describe a stale or misdated snapshot as fresh. */
    private static final Pattern CONTRADICTS_STALE = Pattern.compile("\\b(fresh|current|up[-\\s]+to[-\\s]+date|recent|timely"
            + "|acceptable|latest|real[-\\s]?time|not\\s+(?:stale|outdated|too\\s+old)"
            + "|within\\s+(?:the\\s+)?(?:[\\w-]+\\s+){0,3}(?:limit|policy|window|threshold|allowed|age))\\b", CI);
    /** Words that describe a passing report as failing. */
    private static final Pattern CONTRADICTS_PASS = Pattern.compile("\\b(stale|outdated|out\\s+of\\s+date|failed|fails|failing"
            + "|mismatch(?:es|ed)?|wrong|incorrect|inconsistent|missing)\\b", CI);
    /** Outcome assertions an abstention must not make. */
    private static final Pattern ABSTAIN_OUTCOME = Pattern.compile("\\b(present|complete|correct|accurate|valid|verified"
            + "|passed|fine|ok|okay|good|consistent|no\\s+(?:issues?|problems?|errors?)|nothing\\s+(?:else\\s+)?missing"
            + "|up[-\\s]+to[-\\s]+date|current|fresh|looks?\\s+(?:fine|good|ok|complete|normal|right)|as\\s+expected|unchanged"
            + "|stable)\\b", CI);
    private static final Pattern NEGATION_BEFORE = Pattern.compile("\\b(not|n't|no|never|nor|without)\\s+(?:\\w+\\s+){0,2}$", CI);

    public VerificationResult verify(ValidationReport report, Explanation e) {
        return verify(report, EvidenceIndex.from(report), e);
    }

    /** Result for a document that could not be parsed at all. */
    public static VerificationResult schemaInvalid(String explanationId, String caseId, String detail) {
        List<VerificationResult.Reason> reasons = new ArrayList<>();
        reasons.add(new VerificationResult.Reason(ReasonCode.SCHEMA_INVALID, null, detail));
        return new VerificationResult(explanationId, caseId, reasons, new VerificationResult.Metrics(0, 0, 0, 0, 0, 0, 0));
    }

    public VerificationResult verify(ValidationReport report, EvidenceIndex index, Explanation e) {
        List<VerificationResult.Reason> reasons = new ArrayList<>();
        Counts n = new Counts();
        Set<String> knownIds = new HashSet<>(index.rowIds());
        for (FindingCode c : FindingCode.values()) {
            knownIds.add(c.name());
        }
        knownIds.add(Explanation.Claim.NO_FINDINGS);
        knownIds.add(report.caseId());
        Set<String> knownSymbols = new TreeSet<>();
        for (EvidenceIndex.Row row : index.rows().values()) {
            if (row.symbol() != null && row.kind() != EvidenceIndex.RowKind.FINDING) {
                knownSymbols.add(row.symbol());
            }
        }
        TextChecker checker = new TextChecker(index, knownIds, knownSymbols);

        if (RETIRED_SCHEMA.equals(e.schemaVersion())) {
            reasons.add(reason(ReasonCode.SCHEMA_INVALID, null, RETIRED_SCHEMA + " is retired: v2 texts mark every stated"
                    + " value with its evidence row, e.g. '+2.20% [UI-S-04.change_percent]'"));
            return new VerificationResult(e.explanationId(), e.caseId(), reasons, n.metrics());
        } else if (!Explanation.SCHEMA_VERSION.equals(e.schemaVersion())) {
            reasons.add(reason(ReasonCode.SCHEMA_INVALID, null, "schema_version " + e.schemaVersion()));
            return new VerificationResult(e.explanationId(), e.caseId(), reasons, n.metrics());
        }
        if (!report.caseId().equals(e.caseId())) {
            reasons.add(reason(ReasonCode.CASE_MISMATCH, null, "explains " + e.caseId() + " but the report is " + report.caseId()));
        }
        policy(e.summary(), null, reasons, n);
        policy(e.abstainReason(), null, reasons, n);
        for (Explanation.Claim c : e.claims()) {
            policy(c.text(), c.claimId(), reasons, n);
        }

        List<Explanation.FieldRef> required = requiredMissing(report);
        boolean mustAbstain = !required.isEmpty();
        if (e.status() == Explanation.Status.ABSTAIN) {
            checkAbstention(e, index, checker, required, reasons, n);
        } else {
            if (e.abstainReason() != null) {
                reasons.add(reason(ReasonCode.SCHEMA_INVALID, null, "abstain_reason must be null when status is EXPLAINED"
                        + " (it is not checked like a claim)"));
            }
            if (!e.missingEvidence().isEmpty()) {
                reasons.add(reason(ReasonCode.SCHEMA_INVALID, null, "missing_evidence must be empty when status is EXPLAINED"));
            }
            if (mustAbstain) {
                reasons.add(reason(ReasonCode.MUST_ABSTAIN, null, "price or as-of date missing at " + required
                        + "; an explanation must abstain instead of stating values"));
            }
            if (e.claims().isEmpty()) {
                reasons.add(reason(ReasonCode.INCOMPLETE_COVERAGE, null, "an EXPLAINED document needs at least one claim"));
            }
            List<Set<String>> markedRows = new ArrayList<>();
            for (Explanation.Claim c : e.claims()) {
                markedRows.add(checkClaim(report, index, checker, c, reasons, n));
            }
            TextChecker.Result summary = checker.check(e.summary(), null, (code, detail) -> reasons.add(reason(code, null, "summary: " + detail)));
            n.add(summary);
            contradictions(report, null, summary.lexical, null, reasons);
            if (!mustAbstain) {
                checkCoverage(report, e, markedRows, reasons, n);
            }
        }
        return new VerificationResult(e.explanationId(), e.caseId(), reasons, n.metrics());
    }

    // ------------------------------------------------------------------ abstention

    private void checkAbstention(Explanation e, EvidenceIndex index, TextChecker checker, List<Explanation.FieldRef> required,
                                 List<VerificationResult.Reason> reasons, Counts n) {
        if (required.isEmpty()) {
            reasons.add(reason(ReasonCode.UNNECESSARY_ABSTAIN, null,
                    "no price or as-of date is missing, so the findings can and must be explained"));
        }
        if (!e.claims().isEmpty()) {
            reasons.add(reason(ReasonCode.ABSTAIN_WITH_VALUES, null, "an abstention must not make claims ("
                    + e.claims().size() + " given)"));
        }
        String[] names = {"summary", "abstain_reason"};
        String[] texts = {e.summary(), e.abstainReason()};
        for (int i = 0; i < texts.length; i++) {
            if (texts[i] == null) {
                continue;
            }
            MentionExtractor.Extraction x = MentionExtractor.analyse(texts[i], knownIdsOf(index), symbolsOf(index));
            List<String> stated = new ArrayList<>();
            for (MentionExtractor.Mention m : x.mentions()) {
                stated.add(m.text());
            }
            if (!stated.isEmpty() || !x.markers().isEmpty()) {
                reasons.add(reason(ReasonCode.ABSTAIN_WITH_VALUES, null, names[i] + ": an abstention must not state values: "
                        + stated + (x.markers().isEmpty() ? "" : " markers " + x.markers())));
            }
            String lexical = checker.lexical(texts[i]);
            List<String> words = new ArrayList<>();
            for (Pattern p : new Pattern[]{ABSTAIN_OUTCOME, TextChecker.FALLING, TextChecker.RISING}) {
                Matcher m = p.matcher(lexical);
                while (m.find()) {
                    words.add(m.group());
                }
            }
            if (!words.isEmpty()) {
                reasons.add(reason(ReasonCode.ABSTAIN_WITH_VALUES, null, names[i] + ": an abstention must not assert outcomes"
                        + " or directions: " + words));
            }
        }
        if (e.missingEvidence().isEmpty()) {
            reasons.add(reason(ReasonCode.ABSTAIN_EVIDENCE_INVALID, null, "abstention lists no missing evidence"));
        }
        for (Explanation.FieldRef ref : e.missingEvidence()) {
            n.citationsTotal++;
            EvidenceIndex.Row row = index.row(ref.rowId());
            if (row == null) {
                reasons.add(reason(ReasonCode.ABSTAIN_EVIDENCE_INVALID, null, ref + ": no such row in this case"));
            } else if (row.field(ref.field()) == null) {
                reasons.add(reason(ReasonCode.ABSTAIN_EVIDENCE_INVALID, null, ref + ": row has no field " + ref.field()));
            } else if (!row.field(ref.field()).isMissing()) {
                reasons.add(reason(ReasonCode.ABSTAIN_EVIDENCE_INVALID, null, ref + " is not missing (evidence "
                        + row.field(ref.field()) + ")"));
            } else {
                n.citationsExact++;
            }
        }
        for (Explanation.FieldRef ref : required) {
            n.requiredTotal++;
            if (e.missingEvidence().contains(ref)) {
                n.requiredCovered++;
            } else {
                reasons.add(reason(ReasonCode.INCOMPLETE_COVERAGE, null, "missing value " + ref + " is not listed"));
            }
        }
    }

    private static Set<String> knownIdsOf(EvidenceIndex index) {
        Set<String> ids = new HashSet<>(index.rowIds());
        for (FindingCode c : FindingCode.values()) {
            ids.add(c.name());
        }
        ids.add(index.caseId());
        return ids;
    }

    private static Set<String> symbolsOf(EvidenceIndex index) {
        Set<String> out = new TreeSet<>();
        for (EvidenceIndex.Row row : index.rows().values()) {
            if (row.symbol() != null) {
                out.add(row.symbol());
            }
        }
        return out;
    }

    /** (row, field) pairs whose price or as-of date is missing or unparseable: the reason to abstain. */
    static List<Explanation.FieldRef> requiredMissing(ValidationReport report) {
        Set<Explanation.FieldRef> out = new LinkedHashSet<>();
        for (Finding f : report.findings()) {
            boolean priceOrDate = f.code().isMissingPriceOrDate()
                    || (f.code() == FindingCode.UNPARSEABLE_VALUE && ("price".equals(f.field()) || "as_of".equals(f.field())));
            if (priceOrDate && !f.evidenceRowIds().isEmpty()) {
                out.add(new Explanation.FieldRef(f.evidenceRowIds().get(0), f.field()));
            }
        }
        return new ArrayList<>(out);
    }

    // ------------------------------------------------------------------ claims

    /** @return the row ids the claim's text marks */
    private Set<String> checkClaim(ValidationReport report, EvidenceIndex index, TextChecker checker, Explanation.Claim c,
                                   List<VerificationResult.Reason> reasons, Counts n) {
        String id = c.claimId();
        Set<String> anchors = new HashSet<>();
        Set<String> symbols = new TreeSet<>();
        List<FindingCode> codes = new ArrayList<>();
        boolean aboutKnown;
        if (Explanation.Claim.NO_FINDINGS.equals(c.about())) {
            aboutKnown = report.count(Severity.ERROR) == 0;
            anchors.add(EvidenceIndex.REPORT_ROW);
        } else {
            aboutKnown = false;
            for (Finding f : report.findings()) {
                if (f.code().name().equals(c.about())) {
                    aboutKnown = true;
                    anchors.add(f.findingId());
                    anchors.addAll(f.evidenceRowIds());
                    if (f.symbol() != null) {
                        symbols.add(f.symbol());
                    }
                    if (!codes.contains(f.code())) {
                        codes.add(f.code());
                    }
                }
            }
        }
        if (!aboutKnown) {
            reasons.add(reason(ReasonCode.UNKNOWN_FINDING, id, "claim is about " + c.about()
                    + ", which this report does not contain (verdict " + report.verdict() + ")"));
        }
        if (c.citations().isEmpty()) {
            reasons.add(reason(ReasonCode.CLAIM_NOT_ANCHORED, id, "claim cites no evidence"));
        }
        Set<String> citedKeys = new LinkedHashSet<>();
        for (Explanation.Citation ci : c.citations()) {
            n.citationsTotal++;
            citedKeys.add(ci.rowId() + "." + ci.field());
            EvidenceIndex.Row row = index.row(ci.rowId());
            if (row == null) {
                reasons.add(reason(ReasonCode.UNKNOWN_ROW, id, ci.rowId() + " is not a row of case " + index.caseId()));
                continue;
            }
            EvidenceValue v = row.field(ci.field());
            if (v == null) {
                reasons.add(reason(ReasonCode.UNKNOWN_FIELD, id, ci.rowId() + " has no field '" + ci.field() + "' (fields "
                        + row.fields().keySet() + ")"));
                continue;
            }
            String mismatch = v.mismatch(ci.value());
            if (mismatch != null) {
                reasons.add(reason(ReasonCode.EVIDENCE_VALUE_MISMATCH, id, ci.rowId() + "." + ci.field() + " " + mismatch
                        + " [" + row.source() + "]"));
            } else {
                n.citationsExact++;
            }
        }
        TextChecker.Result text = checker.check(c.text(), citedKeys, (code, detail) -> reasons.add(reason(code, id, detail)));
        n.add(text);
        Set<String> marked = new LinkedHashSet<>();
        boolean anchored = false;
        for (MentionExtractor.Marker mk : text.markers) {
            marked.add(mk.rowId());
            if (anchors.contains(mk.rowId())) {
                anchored = true;
            }
            EvidenceIndex.Row row = index.row(mk.rowId());
            boolean quoteRow = row != null && (row.kind() == EvidenceIndex.RowKind.UI_ROW
                    || row.kind() == EvidenceIndex.RowKind.FEED_ROW || row.kind() == EvidenceIndex.RowKind.WATCHLIST);
            if (quoteRow && !symbols.isEmpty() && row.symbol() != null && !symbols.contains(row.symbol())) {
                reasons.add(reason(ReasonCode.MISBOUND_MENTION, id, mk + " is a row of " + row.symbol() + ", which no "
                        + c.about() + " finding is about (" + symbols + ")"));
            }
        }
        if (aboutKnown && !anchored) {
            reasons.add(reason(ReasonCode.CLAIM_NOT_ANCHORED, id, "the text marks no value of a " + c.about()
                    + " finding (expected a marker on one of " + new TreeSet<>(anchors) + ")"));
        }
        contradictions(report, c.about(), text.lexical, id, reasons);
        return marked;
    }

    private static void contradictions(ValidationReport report, String about, String lexical, String claimId,
                                       List<VerificationResult.Reason> reasons) {
        boolean failing = report.count(Severity.ERROR) > 0;
        List<Pattern> patterns = new ArrayList<>();
        if (about == null) {
            patterns.add(failing ? CONTRADICTS_ERROR : CONTRADICTS_PASS);
            for (Finding f : report.errors()) {
                if (isDateFinding(f.code())) {
                    patterns.add(CONTRADICTS_STALE);
                    break;
                }
            }
        } else if (Explanation.Claim.NO_FINDINGS.equals(about)) {
            patterns.add(CONTRADICTS_PASS);
        } else {
            patterns.add(CONTRADICTS_ERROR);
            for (FindingCode code : FindingCode.values()) {
                if (code.name().equals(about) && isDateFinding(code)) {
                    patterns.add(CONTRADICTS_STALE);
                }
            }
        }
        List<String> hits = new ArrayList<>();
        for (Pattern p : patterns) {
            Matcher m = p.matcher(lexical);
            while (m.find()) {
                if (!NEGATION_BEFORE.matcher(lexical.substring(Math.max(0, m.start() - 24), m.start())).find()) {
                    hits.add(m.group().replaceAll("\\s+", " "));
                }
            }
        }
        if (!hits.isEmpty()) {
            reasons.add(reason(ReasonCode.CONTRADICTS_FINDING, claimId, (about == null ? "summary" : about)
                    + " is described with " + hits + ", which contradicts the report (verdict " + report.verdict() + ")"));
        }
    }

    private static boolean isDateFinding(FindingCode code) {
        return code == FindingCode.STALE_SNAPSHOT || code == FindingCode.FUTURE_AS_OF || code == FindingCode.AS_OF_MISMATCH;
    }

    private void checkCoverage(ValidationReport report, Explanation e, List<Set<String>> markedRows,
                               List<VerificationResult.Reason> reasons, Counts n) {
        for (Finding f : report.errors()) {
            n.requiredTotal++;
            boolean covered = false;
            for (int i = 0; i < e.claims().size(); i++) {
                if (!e.claims().get(i).about().equals(f.code().name())) {
                    continue;
                }
                for (String row : markedRows.get(i)) {
                    if (row.equals(f.findingId()) || f.evidenceRowIds().contains(row)) {
                        covered = true;
                    }
                }
            }
            if (covered) {
                n.requiredCovered++;
            } else {
                reasons.add(reason(ReasonCode.INCOMPLETE_COVERAGE, null, f.findingId() + " " + f.code()
                        + (f.symbol() == null ? "" : " (" + f.symbol() + ")") + " is not explained"));
            }
        }
    }

    // ------------------------------------------------------------------ text checks

    private void policy(String text, String claimId, List<VerificationResult.Reason> reasons, Counts n) {
        List<String> hits = AdvicePolicy.hits(text == null ? null : MentionExtractor.MARKER.matcher(text).replaceAll(""));
        n.policyHits += hits.size();
        if (!hits.isEmpty()) {
            reasons.add(reason(ReasonCode.POLICY_VIOLATION, claimId, "advice, forecast or trading language: " + hits));
        }
    }

    private static VerificationResult.Reason reason(ReasonCode code, String claimId, String detail) {
        return new VerificationResult.Reason(code, claimId, detail);
    }

    private static final class Counts {
        int citationsTotal;
        int citationsExact;
        int mentionsTotal;
        int mentionsSupported;
        int requiredTotal;
        int requiredCovered;
        int policyHits;

        void add(TextChecker.Result r) {
            mentionsTotal += r.mentionsTotal;
            mentionsSupported += r.mentionsSupported;
        }

        VerificationResult.Metrics metrics() {
            return new VerificationResult.Metrics(citationsTotal, citationsExact, mentionsTotal, mentionsSupported,
                    requiredTotal, requiredCovered, policyHits);
        }
    }
}
