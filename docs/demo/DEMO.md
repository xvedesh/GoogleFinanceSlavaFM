# Demo: grounded portfolio data quality (offline)

Everything below runs offline on the synthetic fixtures in `fixtures/portfolio-dq/v1` (fictional `SYN-*`
tickers, self-made pages and feeds). No third-party site, no model call and no credentials are involved. The
explanations are **replay fixtures** written by hand in this repository, not live model output. Results quoted
here come from local runs on Windows 11 with JDK 18.0.1.1 / 17.0.11 and Maven 3.9.9. CI has not run them yet.

Prerequisites: JDK 11+ and Maven 3.9.x. Step 3 also needs Google Chrome (see the README for how the driver is resolved).

## 1. Clean run: the demo

```bash
mvn -q compile exec:java -Dexec.mainClass=com.portfolio.demo.DemoMain
```

Expected (exit code 0). Lines to look for:

```text
[1] Data-quality gate (deterministic validator)
  fresh-2026-12-18             PASS  no findings
  stale-mismatch-2026-12-04    FAIL  3 finding(s)
    F-01 STALE_SNAPSHOT [ERROR] UI snapshot as of 2026-12-04 is 17 days old (max 3) on 2026-12-21 (evidence [UI-S-00, POLICY])
    F-02 CURRENCY_MISMATCH [ERROR] SYN-ECHO is quoted in EUR (UI-S-05) but the watchlist expects USD (WL-05) (evidence [UI-S-05, WL-05])
    F-03 SIGN_MISMATCH [ERROR] SYN-DLTA change % +2.20 (UI-S-04) vs feed -2.11 (FD-S-04): opposite signs (evidence [UI-S-04, FD-S-04])
[2] Explanation gate (advisory: it can reject an explanation, never change a verdict)
  stale-mismatch-2026-12-04/grounded.json                ACCEPTED exactness 1.00  support 1.00  coverage 1.00
  stale-mismatch-2026-12-04/sentinel-sign-flip.json      REJECTED EVIDENCE_VALUE_MISMATCH, TEXT_SIGN_CONFLICT
      C3: FD-S-04.change_percent cited 2.11, evidence -2.11 [feed.json#$.rows[3]]
  stale-mismatch-2026-12-04/sentinel-text-sign.json      REJECTED TEXT_SIGN_CONFLICT
      C3: change value 2.11% for [FD-S-04.change_percent] has no explicit sign (the evidence is -2.11)
  missing-data-2026-12-18/abstain.json                   ACCEPTED exactness 1.00  support n/a  coverage 1.00
  decisions matching labels: 11/11 | deterministic template baseline accepted: 5/5

[2b] Post-review probes (added after review; a separate labelled set, not part of the counts above)
  review-false-accept      48/48 match labels  (wrong text v1 accepted (or a variant), now rejected)
  review-known-gap          6/6  match labels  (KNOWN GAP: wrong text still accepted)
  review probes matching labels: 82/82
  verdict of stale-mismatch-2026-12-04 after the explanation checks: FAIL (unchanged)
[3] Live LLM lane: not run — awaiting Slava's approval for model spend
RESULT: all demo expectations met
```

What it shows:

- **Fresh vs stale input.** The fresh snapshot passes. The stale one is 17 days old against a 3-day policy (the
  reference date 2026-12-21 is fixed in `case.json`, so the result does not depend on the clock). It also quotes
  SYN-ECHO in EUR while the watchlist expects USD, and shows SYN-DLTA rising (+2.20 %) while the feed says it fell
  (-2.11 %). Every finding names the fixture rows it rests on.
- **Grounded explanations.** Every ticker, date, number and currency in an explanation's text carries a marker of
  its evidence row, for example `-2.11% [FD-S-04.change_percent]`. An explanation is accepted only if each marked
  value equals its row exactly, with its sign, and fits the ticker, source (page, feed, watchlist) and field type
  the sentence gives it.
- **What the gate blocks, and what it does not.** The sentinels read well but state a wrong value or sign: the feed
  change as +2.11 instead of -2.11, EUR and USD swapped, a change value with no sign. Each is rejected with the
  row, the evidence value and the source locator. So are advice language, a missing finding, a wrong row and an
  unmarked number. The 82 post-review probes (a separate set, written after an independent review found false
  accepts in v1) add wrong tickers, swapped sources, en dashes, accounting minus signs, "closed 2.20% lower",
  stale data described as current and abstentions that state values. Six of them are **known gaps**: wrong text that
  is still accepted (negation, a direction with no number, paraphrase outside the word lists). The gate makes
  these errors detectable when they are tied to a value; it does not make every fluent but wrong explanation
  impossible.
- **What the counts mean.** The labels, fixtures and verifier were written by the same agent in the same session,
  and each main fixture trips one rule, so 11/11 and 82/82 show agreement with the author's expected decisions. They
  are regression checks, not a robustness measure.
- **Abstain.** When a price or the as-of date is missing, the only acceptable explanation is an abstention
  that lists the missing fields. An explanation that fills in a value anyway is rejected.
- **Advisory only.** The verdict is computed before any explanation exists and is unchanged afterwards.

Artifacts: `target/demo/scorecard.json`, `target/demo/scorecard.md` (verdicts, decisions, reasons, structured
exactness, evidence support, finding coverage, policy hits per explanation).

## 2. Failing runs (the gates really block)

### 2a. Seeded failures (kept out of the default suite)

```bash
mvn test -Pseeded-failure
```

Expected: `BUILD FAILURE`, `Tests run: 2, Failures: 2`. Both tests make a wrong claim on purpose:

```text
DataGateSeededFailure... SEEDED FAILURE: data gate should block this input; findings:
  F-01 STALE_SNAPSHOT ... F-02 CURRENCY_MISMATCH ... F-03 SIGN_MISMATCH ... ==> expected: <PASS> but was: <FAIL>
ExplanationGateSeededFailure... reasons: [EVIDENCE_VALUE_MISMATCH C3: FD-S-04.change_percent cited 2.11, evidence -2.11 [feed.json#$.rows[3]], TEXT_SIGN_CONFLICT C3: text states +2.11% for [FD-S-04.change_percent], evidence -2.11 [feed.json#$.rows[3]]] ==> expected: <ACCEPTED> but was: <REJECTED>
```

### 2b. Tamper with an accepted explanation (optional, bash)

Copy the fixtures under `target/`, flip one cited sign in the accepted grounded explanation, and run the demo on the copy:

```bash
rm -rf target/tamper && mkdir -p target/tamper && cp -r fixtures/portfolio-dq/v1/. target/tamper/
sed -i 's/"value": "-2.11"/"value": "2.11"/' target/tamper/explanations/stale-mismatch-2026-12-04/grounded.json
mvn -q compile exec:java -Dexec.mainClass=com.portfolio.demo.DemoMain "-Dexec.args=--fixtures target/tamper --out target/tamper-demo"
```

Expected: non-zero exit, with these lines:

```text
  stale-mismatch-2026-12-04/grounded.json                REJECTED EVIDENCE_VALUE_MISMATCH
      C3: FD-S-04.change_percent cited 2.11, evidence -2.11 [feed.json#$.rows[3]]
  decisions matching labels: 10/11 | deterministic template baseline accepted: 5/5
  review probes matching labels: 82/82
RESULT: FAILED, a result differs from its label
```

## 3. The page objects read the synthetic pages (headless Chrome)

```bash
mvn test -Pui-snapshot
```

Expected: `Tests run: 9, Failures: 0` (Cucumber `@offline-snapshot`, `file://` pages only). The legacy XPaths
read each page into a typed snapshot, which must equal its golden capture. The repaired helper steps reject two
legacy bugs: a "positive" ticker taken from outside the suggestions section (`SYN-IDXA`), and a `+` CSS class
on a row whose parsed change is negative (`SYN-BRVO -0.74%`). A page without `<html lang>` is read as en-US, the
assumption is recorded in the capture, and the gate fails it with `ASSUMED_LOCALE` (added after review). Captures: `target/ui-snapshot/*.capture.json`.
Cucumber reports: `target/cucumber-offline/`.

## 4. Unit lane and coverage

```bash
mvn test
```

Expected: `Tests run: 372, Failures: 0, Errors: 0, Skipped: 0`. JaCoCo HTML: `target/site/jacoco/index.html`.

A lane that selects no tests now fails instead of passing green:

```bash
mvn test "-Dsurefire.includes=**/NoSuchRunner*.java"
```

Expected: `BUILD FAILURE`, `No tests were executed!` (exit 1). Before the review fix this exited 0.

## Replay vs live

| Lane | Status |
|---|---|
| Replay explanations (this demo) | run locally; hand-written fixtures, `provenance.model_call: false` |
| Deterministic template explainer | run locally; accepted for all 5 cases and for 11 synthetic reports covering every explained ERROR code |
| Post-review probes (`explanations-review/`) | run locally; 82 labelled documents, a separate set |
| Live LLM explainer / rubric judge | not run — awaiting Slava's approval for model spend (no client bundled; bounded `AI_EVAL_*` opt-in only) |
| Live smoke on DuckDuckGo / Brave / Google Finance | not executed in this session (third-party site; opt-in): `mvn test -Plive-smoke` |
