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
  stale-mismatch-2026-12-04/sentinel-sign-flip.json      REJECTED EVIDENCE_VALUE_MISMATCH
      C3: FD-S-04.change_percent cited 2.11, evidence -2.11 [feed.json#$.rows[3]]
  missing-data-2026-12-18/abstain.json                   ACCEPTED exactness 1.00  support n/a  coverage 1.00
  decisions matching labels: 11/11 | deterministic template baseline accepted: 5/5
  verdict of stale-mismatch-2026-12-04 after the explanation checks: FAIL (unchanged)
[3] Live LLM lane: not run — awaiting Slava's approval for model spend
RESULT: all demo expectations met
```

What it shows:

- **Fresh vs stale input.** The fresh snapshot passes. The stale one is 17 days old against a 3-day policy (the
  reference date 2026-12-21 is fixed in `case.json`, so the result does not depend on the clock). It also quotes
  SYN-ECHO in EUR while the watchlist expects USD, and shows SYN-DLTA rising (+2.20 %) while the feed says it fell
  (-2.11 %). Every finding names the fixture rows it rests on.
- **Grounded explanations.** An explanation is accepted only if every cited row, field and value matches the
  evidence exactly, and every ticker, date, number and currency in its text is cited.
- **Fluent but wrong cannot pass.** The sentinel reads well but cites the feed change as 2.11 instead of -2.11,
  and it is rejected with the row, the evidence value and the source locator. Two other sentinels (EUR/USD swap,
  dropped minus sign in the text) are rejected the same way. So are advice language, a missing finding, a
  wrong row and an uncited number.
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
ExplanationGateSeededFailure... reasons: [EVIDENCE_VALUE_MISMATCH C3: FD-S-04.change_percent cited 2.11, evidence -2.11 [feed.json#$.rows[3]]] ==> expected: <ACCEPTED> but was: <REJECTED>
```

### 2b. Tamper with an accepted explanation (optional, bash)

Copy the fixtures under `target/`, flip one sign in the accepted grounded explanation, and run the demo on the copy:

```bash
rm -rf target/tamper && mkdir -p target/tamper && cp -r fixtures/portfolio-dq/v1/. target/tamper/
sed -i 's/"value": "-2.11"/"value": "2.11"/' target/tamper/explanations/stale-mismatch-2026-12-04/grounded.json
mvn -q compile exec:java -Dexec.mainClass=com.portfolio.demo.DemoMain "-Dexec.args=--fixtures target/tamper --out target/tamper-demo"
```

Expected: non-zero exit, with these lines:

```text
  stale-mismatch-2026-12-04/grounded.json                REJECTED EVIDENCE_VALUE_MISMATCH, TEXT_SIGN_CONFLICT
      C3: FD-S-04.change_percent cited 2.11, evidence -2.11 [feed.json#$.rows[3]]
  decisions matching labels: 10/11 | deterministic template baseline accepted: 5/5
RESULT: FAILED, a result differs from its label
```

## 3. The page objects read the synthetic pages (headless Chrome)

```bash
mvn test -Pui-snapshot
```

Expected: `Tests run: 8, Failures: 0` (Cucumber `@offline-snapshot`, `file://` pages only). The legacy XPaths
read each page into a typed snapshot, which must equal its golden capture. The repaired helper steps reject two
legacy bugs: a "positive" ticker taken from outside the suggestions section (`SYN-IDXA`), and a `+` CSS class
on a row whose parsed change is negative (`SYN-BRVO -0.74%`). Captures: `target/ui-snapshot/*.capture.json`.
Cucumber reports: `target/cucumber-offline/`.

## 4. Unit lane and coverage

```bash
mvn test
```

Expected: `Tests run: 195, Failures: 0, Errors: 0, Skipped: 0`. JaCoCo HTML: `target/site/jacoco/index.html`.

## Replay vs live

| Lane | Status |
|---|---|
| Replay explanations (this demo) | run locally; hand-written fixtures, `provenance.model_call: false` |
| Deterministic template explainer | run locally; accepted for all 5 cases |
| Live LLM explainer / rubric judge | not run — awaiting Slava's approval for model spend (no client bundled; bounded `AI_EVAL_*` opt-in only) |
| Live smoke on DuckDuckGo / Brave / Google Finance | not executed in this session (third-party site; opt-in): `mvn test -Plive-smoke` |
