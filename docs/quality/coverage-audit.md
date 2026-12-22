# Coverage and integrity audit (Task 1)

Scope: the existing Selenium/Cucumber framework at the baseline commit, what its tests really prove, and the
repairs made before any new feature work. The Task 2 feature (grounded explanation layer) is documented
separately in `docs/feature/grounded-explanation-layer.md`. Only its head-state test counts and coverage are listed
here (§2, §6).

All results below are **local** runs on Slava's Windows machine, **synthetic fixtures** unless stated otherwise.
Nothing here is remote CI. Test counts come from Surefire/Cucumber JUnit XML (summarised by
`docs/quality/artifacts/*/…-lane.json`), not from grep.

## 1. Baseline

| Item | Value |
|---|---|
| Repository | https://github.com/xvedesh/GoogleFinanceSlavaFM (default branch `master`) |
| Baseline commit | `6df84b26ee30e0a7f0e6e17cbcebb89c2d4f6519` (2026-12-21 remote HEAD) |
| Work branch | `feature/grounded-portfolio-dq` (created from the baseline commit) |
| OS | Windows 11 Pro 10.0.26200 |
| Java | Oracle JDK 18.0.1.1 runtime; compile target kept at `release 11` |
| Maven | 3.9.9 (cached distribution, called directly; no wrapper added, see §9) |
| Browser | Google Chrome 159.0.8154.108; ChromeDriver 159.0.8154.112 resolved by WebDriverManager 5.7.0 into `target/webdrivermanager` |
| Libraries | Selenium 3.141.59, Cucumber 7.14.0 (JUnit 4 runner), JUnit 5.9.1 (+ vintage engine, added), Apache POI 4.1.2, JaCoCo 0.8.12 |

What the baseline contains: one feature file (`Stocks.feature`), one Scenario Outline tagged `@SuggestedStocks`
with two examples. Each example searches a live search engine (DuckDuckGo, Brave), opens the Google Finance
result, checks the title, then compares the "You may be interested in" tickers with `Stocks.xlsx`.
The README and the brief still say "Google/Bing"; commit `508a2fb` (2026-01-21) switched the examples to
DuckDuckGo and Brave. The current source is the reference here.

## 2. Commands run and exit codes

Baseline (on `6df84b26`, evidence in `docs/quality/artifacts/baseline/`):

| # | Command | Exit | Result |
|---|---|---|---|
| B1 | `mvn test-compile` | 0 | 15 test sources compile (`01-test-compile.log`) |
| B2 | `mvn dependency:tree` | 0 | `02-dependency-tree.log` |
| B3 | `mvn test -Dcucumber.execution.dry-run=true` | 0 | **Tests run: 0, BUILD SUCCESS** (`03-mvn-test-dryrun.log`) |
| B4 | Cucumber CLI `io.cucumber.core.cli.Main --dry-run --glue com.step_defs src/test/resources/features` | 0 | 2 scenarios / 12 steps listed, reported as "passed" although nothing ran (`04-cucumber-dryrun.log`, `04-cucumber-dryrun-junit.xml`) |
| B5 | `mvn org.jacoco:jacoco-maven-plugin:0.8.12:prepare-agent test` + JaCoCo CLI report over `target/test-classes` | 0 | Tests run: 0; 0 % line and branch coverage (`05-mvn-test-jacoco.log`, `jacoco-baseline-*.csv`) |
| B6 | `java BaselineProbe` against the compiled baseline classes (no browser, no network) | 0 | Reproduces the utility defects listed in §4 (`regression-proof-on-baseline.txt`, source `BaselineProbe.java`) |

After the repairs (Task 1 state, evidence in `docs/quality/artifacts/after/`, exit codes in `exit-codes.txt`):

| # | Command | Exit | Result |
|---|---|---|---|
| A1 | `mvn clean test` | 0 | 142 tests, 142 passed (`10-unit.log`, `unit-lane.json`) |
| A2 | `mvn test -Pui-snapshot` | 0 | 8 Cucumber scenarios, 8 passed, headless Chrome on local `file://` pages (`11-ui-snapshot.log`, `ui-snapshot-lane.json`, `cucumber-offline-junit.xml`) |
| A3 | `mvn test -Pseeded-failure` | 1 (expected) | 1 test, 1 failed for the named reason (`12-seeded-failure.log`) |
| A4 | `mvn test -Dsurefire.includes=**/CukesRunner.java -Dgf.browser=netscape -Denv1=http://127.0.0.1:9/ -Denv2=http://127.0.0.1:9/` | 1 (expected) | Live scenarios refused by the opt-in guard; no browser started, no site contacted (`13-live-smoke-refused.log`) |
| A5 | `mvn test -Plive-smoke -Dcucumber.execution.dry-run=true -Dgf.browser=netscape -Denv1=… -Denv2=…` | 0 | Read-only listing: 2 live scenarios discovered, nothing executed (`14-live-smoke-dryrun.log`) |

A4 and A5 use an invalid browser name and an unroutable URL as a second safety net, so they cannot reach a
third-party site even if the guard were broken.

At the branch head (after Task 2, the CI commit and the fixes from the independent review, §11; same commands,
evidence in `docs/quality/artifacts/after/head/`):

| # | Command | Exit | Result |
|---|---|---|---|
| H1 | `mvn clean test` | 0 | 372 tests, 372 passed: 142 from Task 1, 36 data-gate tests added after review (`PostReviewDataGateTest`), 194 for the explanation layer (`EvidenceAndTextChecksTest` 70, `ExplanationVerifierTest` 108 including the 82 post-review probes, `TemplateCoverageTest` 12, `LiveLaneAndScorecardTest` 4) |
| H2 | `mvn test -Pui-snapshot` | 0 | 9 scenarios, 9 passed (the 9th, added after review: a page without `<html lang>` records the en-US assumption and fails with `ASSUMED_LOCALE`) |
| H3 | `mvn test -Pseeded-failure` | 1 (expected) | 2 tests, 2 failed for the named reasons (data gate: `expected: <PASS> but was: <FAIL>` with F-01..F-03; explanation gate: `expected: <ACCEPTED> but was: <REJECTED>` with `EVIDENCE_VALUE_MISMATCH` and `TEXT_SIGN_CONFLICT`) |
| H4 / H5 | as A4 / A5 | 1 / 0 (expected) | refused, 0 browsers started / 2 scenarios listed, nothing executed |
| H6 | `mvn -q compile exec:java -Dexec.mainClass=com.portfolio.demo.DemoMain` | 0 | `RESULT: all demo expectations met`: verdicts 5/5, main explanations 11/11, post-review probes 82/82, template 5/5 (`15-demo.log`, `scorecard.md`) |
| H7 | the same demo on a copy of the fixtures with one cited sign flipped in the accepted stale explanation | 1 (expected) | `REJECTED EVIDENCE_VALUE_MISMATCH`, `decisions matching labels: 10/11` (`16-demo-tampered.log`) |
| H8 | the workflow's commands on JDK 17.0.11 | 0 / 0 / 1 (expected) / 0 | unit 372 (count floor met), demo, seeded-failure, ui-snapshot 9 (count floor met) (`ci-local-jdk17-*.txt`); YAML parsed with PyYAML (`ci-workflow-yaml-validation.txt`) |
| H9 | `mvn -o test -Dsurefire.includes=**/NoSuchRunner*.java` (JDK 17) | 1 (expected) | `No tests were executed!` Before the review fix this exited 0 (`17-zero-test-selection-fails.log`) |

## 3. Inventory

| Suite / entry point | Discovered | Executed | Passed | Failed | Skipped | Blocked / not run |
|---|---|---|---|---|---|---|
| **Baseline** `mvn test` (Surefire, JUnit Platform provider) | 0 | 0 | 0 | 0 | 0 | `CukesRunner` (JUnit 4) never discovered |
| **Baseline** Cucumber `--dry-run` | 2 scenarios | 0 | (2 "passed" by dry run) | 0 | 0 | — |
| **Baseline** live `@SuggestedStocks` (DuckDuckGo, Brave → Google Finance) | 2 | 0 | — | — | — | not executed in this session (third-party site; opt-in) |
| **Baseline** `FailedTestRunner` (`@target/rerun.txt`) | 0 | 0 | — | — | — | needs a prior failed run |
| **After** unit lane `mvn test` | 142 | 142 | 142 | 0 | 0 | — |
| **After** offline UI lane `mvn test -Pui-snapshot` | 8 | 8 | 8 | 0 | 0 | — |
| **After** seeded failure `mvn test -Pseeded-failure` | 1 | 1 | 0 | 1 (intended) | 0 | — |
| **After** live smoke `mvn test -Plive-smoke` | 2 | 0 | — | — | — | not executed in this session (third-party site; opt-in) |

Unit lane breakdown (from `unit-lane.json`): LocaleNumberParserTest 56, MoneyAndDateParserTest 34,
PortfolioDataValidatorTest 17, FixtureDatasetTest 10, LegacyUtilitiesTest 9, WatchlistReadersTest 6,
SnapshotAndCaseLoaderTest 5, ArchitectureTest 3, TickerMembershipTest 2 (parameterised cases are counted
individually by the runner).

## 4. Integrity findings

Each finding was shown by running or inspecting the code, not by reading the README.

| ID | Finding | How it was shown | Repair |
|---|---|---|---|
| I-01 | **Fake green build.** `mvn test` ran **0 tests** and reported BUILD SUCCESS. Surefire picked the JUnit Platform provider (JUnit 5 on the classpath) and there was no vintage engine, so the JUnit 4 `CukesRunner` was never discovered. | B3, B5 | Added `junit-vintage-engine`; each lane selects its runner explicitly (`surefire.includes` per profile). |
| I-02 | `testFailureIgnore=true`: even a discovered failing test would still give BUILD SUCCESS. | pom inspection | Removed. A3 proves a failure now fails the build (exit 1). |
| I-03 | `parallel=methods`, `threadCount=4`, `perCoreThreadCount` have no effect with the JUnit Platform provider. The README's "parallel execution capabilities" claim has no working mechanism behind it. | pom + Surefire docs; B3 | Inert settings removed; README corrected (docs commit). |
| I-04 | README claims Selenium Grid / Docker support. There is no `RemoteWebDriver` or Grid code. `git log -S RemoteWebDriver` finds only unused imports in `a99faa4`, removed in `a793b98`. | git history, source search | README corrected. `Driver` javadoc states it is a local per-thread driver pool. |
| I-05 | **Log-only steps.** `identifySuggestedStocks()` and `identifySuggestedStocksPositiveDynamic()` only `System.out.println` the differences. The two business "Then" steps could never fail. | source inspection | Both now assert (see I-14, I-15, matrix rows 1–2) and return typed results. |
| I-06 | Weak assertion. `validateSearchResults` used `assertTrue(a.equalsIgnoreCase(b))` with no message, and `get(0)` threw `IndexOutOfBoundsException` when there were no results. | source inspection | Waits for non-empty results, then `assertEquals` (case-insensitive) with expected vs actual. |
| I-07 | 17 s of fixed `Thread.sleep` per scenario (3+3 in `gglFinanceSearch`, 3+3+5 in `validateSearchResults`). `InterruptedException` was swallowed. | source inspection | Explicit `WebDriverWait` (default 15 s, `-Dgf.wait.seconds`). `waitFor` is kept but deprecated and restores the interrupt flag. |
| I-08 | `ConfigurationReader` swallowed the load exception, then failed later with an NPE. | B6: `properties is null` when run outside the repo root | Fails fast with the path. `-Dgf.config=<file>` and per-key `-D<key>=` overrides added; defaults unchanged. |
| I-09 | `-DBROWSER=…` was ignored: `browser` stayed `null`, so the switch threw an NPE. An unknown browser also gave an NPE. | B6: `G-BROWSER-PROP -> NullPointerException` | Property honoured. Unknown names throw `IllegalArgumentException` naming the value, before any driver starts. `chrome-headless` gets a fixed 1366×900 viewport. |
| I-10 | `Driver` called `WebDriverManager.clearDriverCache()` before every start. That deleted the shared `~/.cache/selenium`, forced a network download per scenario, and could delete a binary another thread was launching. | source inspection | Removed. Driver cache is now project-local (`target/webdrivermanager`). An explicit `-Dwebdriver.chrome.driver` (CI) skips WebDriverManager. |
| I-11 | The `@After` hook called `Driver.getDriver()` to take a screenshot. When setup had failed, that started a new browser. | source inspection; A4 shows no `Browser:` line after a refused setup | Screenshot only if `Driver.isActive()`. |
| I-12 | `ExcelUtil.getDataList()` returned the header as the first data row (7 rows for 6 symbols). `StocksMapping` hid this by dropping any value equal to "Symbol". `HashSet`s in `StocksMapping` and `PageUtils` silently collapsed duplicate tickers. Cells were read via `toString()`, blank rows caused an NPE, and the stream was never closed. | B6: `size=7, first row={Symbol=Symbol}` | Header excluded; `DataFormatter(Locale.US)`; blank rows skipped; try-with-resources; duplicates kept and asserted. |
| I-13 | Hard-coded working-directory paths (`src/test/resources/Stocks.xlsx`, `config.properties`). | B6 run from another folder: `FileNotFoundException` | `-Dgf.watchlist.xlsx`, `-Dgf.watchlist.sheet`, `-Dgf.config` overrides; defaults unchanged. |
| I-14 | **Unscoped locator.** `positiveDynamicStocks` (`//span[contains(text(),'+')]/ancestor::div[contains(@class,'SxcTic')]/…`) matches rows anywhere on the page, not only inside the suggestions section. | A2, scenario "not scoped": the legacy locator returns `SYN-ALFA,SYN-IDXA`; `SYN-IDXA` sits in a separate "Market indexes" block of `ui-only/scope-leak.html` | Locator kept. The repaired step asserts its tickers are inside the section and fails naming `SYN-IDXA`. |
| I-15 | **Sign error.** A row counts as "positive" if *any* span in it contains '+'. A falling ticker whose absolute change is shown with a stray '+' is reported as rising. | A2, scenario "marks a falling ticker as positive": the legacy locator returns `SYN-BRVO` (change "+0.65", change % "-0.74%") | Positive now means parsed change % > 0. The repaired step fails with `legacy '+' classification disagrees with the parsed change %: [SYN-BRVO -0.74%]`. |
| I-16 | `getCurrentPage()` threw an NPE when `currEnv` was unset. | B6: `G-CURRENV -> NullPointerException` | `IllegalStateException` with a message. |
| I-17 | The live scenarios depend on personalised, changing third-party content (search ranking, Google Finance's personalised suggestions). An exact membership assertion cannot be deterministic there, and running it means automated traffic to third-party sites. | design review | Live smoke is opt-in (`-Plive-smoke`, guard in `Hooks.setUp` and `BrowserUtils.getSearchEngine`). The deterministic assertions run on synthetic local pages. Live membership is reported, and asserted only with `-Dgf.membership=require-all`. |
| I-18 | Found during repair: a separate `@Before(order = 0)` guard hook does **not** stop later before-hooks in Cucumber 7.14. The browser hook still ran (`Browser: netscape` printed). | first A4 attempt | The guard runs inside `Hooks.setUp()` before `Driver.getDriver()`. A4 now shows no driver start. |

Data note: `Stocks.xlsx` holds six real ticker symbols and no prices, so it is not a financial record. It is
kept as the legacy watchlist. All new fixtures use fictional `SYN-*` tickers and labelled synthetic values.

## 5. Coverage matrix

Critical rules of a watchlist / market-snapshot check. "Baseline tests" means what actually executed at
`6df84b26`, which was nothing (I-01), so the column describes what *would* have run live.

| # | Rule | Expected assertions | Baseline tests | Gap | Repair and tests now |
|---|---|---|---|---|---|
| 1 | Expected ticker membership | present / missing / unexpected; duplicates on either side | `identifySuggestedStocks` (live, log-only) | No assertion; duplicates hidden by `HashSet` | `TickerMembership`, validator `MISSING_EXPECTED_TICKER` (ERROR, or WARN in report mode), `UNEXPECTED_TICKER` (INFO), `DUPLICATE_TICKER`. Tests: `TickerMembershipTest`, `PortfolioDataValidatorTest.membership*/duplicates*`, offline scenario "Repaired legacy steps…", `missing-data` case |
| 2 | Positive movers | scoped to the section; sign from parsed change % | `identifySuggestedStocksPositiveDynamic` (live, log-only) | Unscoped (I-14); '+' text heuristic (I-15) | Repaired step asserts both. Offline scenarios `scope-leak`, `sign-error`; `ValidationReport.positiveMovers()` |
| 3 | Number parsing | locale-declared decimal/grouping; U+2212 minus; accounting `(6.82)`; NBSP / narrow NBSP / apostrophe grouping; malformed input rejected; placeholders are MISSING, not 0 | none | No numeric parsing existed | `LocaleNumberParser`, `MoneyParser` (exact `BigDecimal`). `LocaleNumberParserTest` (56 cases), `MoneyAndDateParserTest`, `fresh-de-DE` case equal to its canonical feed |
| 4 | Date parsing (as-of) | per-locale patterns; strict resolver; `01/02/2026` is Jan 2 in en-US and Feb 1 in en-GB; impossible dates rejected | none | — | `AsOfDateParser`; `MoneyAndDateParserTest`; `MISSING_AS_OF`, `UNPARSEABLE_VALUE` |
| 5 | Currency | displayed symbol vs explicit ISO field; quote currency vs watchlist and vs feed | none | — | `CURRENCY_MISMATCH` (UI vs watchlist, UI vs feed), `UNKNOWN_CURRENCY`; `stale-mismatch` case F-02 |
| 6 | Sign consistency | change vs change %; direction cue vs value; UI vs feed | none (the '+' heuristic was wrong, I-15) | — | `SIGN_MISMATCH` (3 variants); `sign-error` case; `stale-mismatch` F-03 |
| 7 | Change arithmetic | change % ≈ change / previous close, within tolerance | none | — | `INCONSISTENT_CHANGE` (tested at and beyond tolerance) |
| 8 | Missing data | placeholders "—", "-", "N/A" for price, change, as-of | none | — | `MISSING_PRICE`, `MISSING_CHANGE`, `MISSING_AS_OF`; `missing-data` case |
| 9 | Staleness | as-of vs reference date; limit inclusive; future dates | none | — | `STALE_SNAPSHOT` (3 days pass, 4 fail), `FUTURE_AS_OF`; reference date comes from the policy, never the system clock (`ArchitectureTest`) |
| 10 | Source-to-target reconciliation | UI vs JSON feed: price within tolerance, same as-of, every UI ticker in the feed | none | — | `PRICE_MISMATCH` (0.01 accepted, 0.02 rejected), `AS_OF_MISMATCH`, `MISSING_IN_FEED` (WARN) |
| 11 | Input fixture integrity | strict CSV/XLSX/JSON schemas; unknown fields rejected; `synthetic: true` required; CSV and XLSX twins equal regardless of JVM locale/time zone | none | — | `WatchlistReadersTest`, `SnapshotAndCaseLoaderTest` |
| 12 | Page-reading layer | POM output equals a checked-in typed capture; legacy locator agrees with the typed capture | none | — | Offline UI lane, 5 cases × golden compare + legacy-locator parity |
| 13 | Search flow (live) | first result title; Google Finance title | live only | Weak assertion, sleeps (I-06, I-07) | Explicit waits + `assertEquals`. **Repaired but not executed in this session** (third-party site; opt-in) |
| 14 | Driver / config initialisation | browser property honoured; clear failure for bad config | none | I-08, I-09, I-10 | `LegacyUtilitiesTest`; the headless Chrome lane exercises the real driver start |
| 15 | Live opt-in | live scenarios never run by default | none | — | `LegacyUtilitiesTest.liveSmokeIsOptIn`; A4 |

Browser and platform coverage: only **Chrome 159 headless on Windows 11** ran. The Firefox branches of
`Driver` were not executed. Headed Chrome is used only by the live lane, which was not run.

## 6. Line and branch coverage (JaCoCo 0.8.12)

Tool: JaCoCo agent through `jacoco-maven-plugin` (`prepare-agent` + `report`, bound to `test`). For the
`target/test-classes` scope, the JaCoCo CLI `report` command was run on the same `.exec` files. Lanes keep
separate `.exec` files (`target/jacoco.exec`, `target/jacoco-ui-snapshot.exec`); "merged" is an explicit
`jacoco merge` of the two. Summary: `docs/quality/artifacts/after/coverage-summary.json`.

| Scope (denominator) | Baseline (`mvn test`) | After, unit lane | After, UI lane | After, merged |
|---|---|---|---|---|
| Legacy classes: the 13 baseline classes in `target/test-classes` | lines 0/182 (0 %), branches 0/46 (0 %) | 72/252 (28.6 %), 25/92 (27.2 %) | 144/252 (57.1 %), 54/92 (58.7 %) | 162/252 (64.3 %), 61/92 (66.3 %) |
| Legacy logic subset `ExcelUtil` + `StocksMapping` + `PageUtils` | 0/93 (0 %), 0/33 (0 %) | 47/127 (37.0 %), 17/59 (28.8 %) | 97/127 (76.4 %), 42/59 (71.2 %) | 102/127 (80.3 %), 44/59 (74.6 %) |
| New pure module `com.portfolio.dq.*` (`target/classes`, 36 classes) | did not exist | 1037/1106 (93.8 %), 488/586 (83.3 %) | 859/1106 (77.7 %), 340/586 (58.0 %) | 1043/1106 (94.3 %), 488/586 (83.3 %) |

Notes:
- The legacy denominators grew (182 → 252 lines) because the repaired classes have more code (waits,
  assertions, overrides). The percentages are comparable only as "0 % executed" vs "now executed".
- Still unexecuted legacy code: `StocksStepDefs` (0/13), `Brave`/`DuckDuckGo` page objects (0/5 each), the
  search paths of `BrowserUtils`/`PageUtils`. All of it is reachable only through the live lane.
- The 36 classes in the pure module are the Task 1 state (packages `io`, `model`, `parse`, `validate`).

At the branch head (`docs/quality/artifacts/after/head/coverage-summary.json`, same tool and method):

| Scope (denominator) | Unit lane | UI lane | Merged |
|---|---|---|---|
| Legacy, the 13 baseline classes | 72/258 (27.9 %), 25/96 (26.0 %) | 149/258 (57.8 %), 57/96 (59.4 %) | 167/258 (64.7 %), 64/96 (66.7 %) |
| Legacy logic subset | 47/127 (37.0 %), 17/59 (28.8 %) | 97/127 (76.4 %), 42/59 (71.2 %) | 102/127 (80.3 %), 44/59 (74.6 %) |
| `com.portfolio.dq.*` (36 classes) | 1136/1207 (94.1 %), 556/670 (83.0 %) | 914/1207 (75.7 %), 384/670 (57.3 %) | 1145/1207 (94.9 %), 557/670 (83.1 %) |
| `com.portfolio.explain` (38 classes, Task 2) | 1576/1663 (94.8 %), 831/985 (84.4 %) | not exercised | 1576/1663 (94.8 %), 831/985 (84.4 %) |
| `com.portfolio.demo` (1 class) | 63/77 (81.8 %), 38/50 (76.0 %) | not exercised | 63/77 (81.8 %), 38/50 (76.0 %) |
| All of `target/classes` (75 classes) | 2775/2947 (94.2 %), 1425/1705 (83.6 %) | 914/2947 (31.0 %), 384/1705 (22.5 %) | 2784/2947 (94.5 %), 1426/1705 (83.6 %) |

The legacy denominator grew from 252 to 258 lines because of the CI-only `-Dgf.chrome.args` option in `Driver`.

## 7. Repairs made (where)

| Area | Files |
|---|---|
| Build: test discovery, no ignored failures, lanes as profiles, JaCoCo | `pom.xml` (profiles `ui-snapshot`, `seeded-failure`, `live-smoke`) |
| Driver / config / waits | `com/utilities/Driver.java`, `ConfigurationReader.java`, `BrowserUtils.java`, `PageUtils.java` |
| Excel input | `com/utilities/ExcelUtil.java`, `com/mapping/StocksMapping.java` |
| Live opt-in | `com/utilities/LiveSmokeGuard.java`, `com/step_defs/Hooks.java` |
| Page reading separated from comparison | `com/pages/GoogleFinance.java` (legacy locators unchanged, row-level locators added), `com/readers/GoogleFinanceSnapshotReader.java` (POM → typed `MarketSnapshot`, displayed strings only) |
| Pure comparison module (no Selenium, no clock) | `src/main/java/com/portfolio/dq/{model,parse,validate,io}` |
| Synthetic, versioned fixtures | `fixtures/portfolio-dq/v1/` (README there lists every file and case) |
| Offline UI lane | `com/runners/OfflineSnapshotRunner.java`, `com/step_defs/OfflineSnapshotStepDefs.java`, `src/test/resources/features/offline/OfflineSnapshot.feature` |
| Seeded failure | `src/test/java/com/portfolio/seeded/DataGateSeededFailure.java` |

The public entry points still work: `Stocks.feature`, `CukesRunner`, `FailedTestRunner`, `GFPage`/`SearchPage`,
the step texts, and the `config.properties` keys.

## 8. Regression proof per gap

| Gap | Proof that the repair holds | Baseline behaviour |
|---|---|---|
| I-01, I-02 fake green | A3: `mvn test -Pseeded-failure` exits 1 with `expected: <PASS> but was: <FAIL>` and lists F-01 `STALE_SNAPSHOT`, F-02 `CURRENCY_MISMATCH`, F-03 `SIGN_MISMATCH` | 0 tests, BUILD SUCCESS (B3, B5) |
| I-05, I-14 unscoped/log-only | Scenario "The legacy positive-dynamic XPath is not scoped…": the legacy locator returns `SYN-ALFA,SYN-IDXA`; the repaired step throws `…outside the suggestions section: [SYN-IDXA]` | Baseline method prints the list; no assertion (inspection) |
| I-05, I-15 sign heuristic | Scenario "The legacy '+' text classification…": the repaired step throws `…disagrees with the parsed change %: [SYN-BRVO -0.74%]` | Would print `SYN-BRVO` as a positive mover |
| Rule 1 membership | Scenario "Repaired legacy steps…" on the synthetic workbook: all 6 present, positive movers `[SYN-ALFA, SYN-CHRL]` | Printed only |
| I-09 BROWSER | `LegacyUtilitiesTest.browserSystemPropertyIsHonouredAndUnknownBrowsersFailBeforeAnyDriverStarts` | NPE (B6) |
| I-12 header row | `LegacyUtilitiesTest.excelUtilNoLongerReturnsTheHeaderAsData` (6 rows) | 7 rows, first `{Symbol=Symbol}` (B6) |
| I-08, I-13 config/paths | `LegacyUtilitiesTest.configurationCanBeOverriddenWithoutEditingTheFile`, `workbookIsConfigurable…` | NPE / FileNotFoundException (B6) |
| I-16 currEnv | `LegacyUtilitiesTest.currentPageRequiresAnEnvironment` | NPE (B6) |
| I-11, I-17, I-18 live opt-in | A4: 2 errors `Live smoke is opt-in…`, no `Browser:` line, no chromedriver process left | Live scenarios run on any `mvn test` that discovers them |
| Rules 3–11 data checks | `FixtureDatasetTest.everyCaseMatchesItsLabels`: every case reproduces its labelled verdict and error codes exactly. `staleMismatchFindingsCiteTheExactRows` pins row IDs, expected and actual values | No such checks existed |

## 9. Decisions

- **Maven**: the cached Maven 3.9.9 is called directly. No wrapper was added because it would add
  scripts that download Maven on first use, and any Maven 3.9.x on `PATH` builds this project. CI uses the
  runner's Maven.
- **Java**: compile target stays `release 11` (no records/text blocks). Runs on JDK 18 locally; the CI workflow
  uses JDK 17.
- **Selenium 3.141.59 kept**: it drives Chrome 159 headless through ChromeDriver 159 without problems (A2), so
  an upgrade was not needed for reproducibility. WebDriverManager downloads the matching ChromeDriver from
  the official Chrome for Testing endpoint into `target/`. CI passes its preinstalled driver instead.
- **Selenium text normalisation**: `getText()` returns NBSP (U+00A0) as a plain space. The de-DE golden
  capture records what Selenium returns, and the parser accepts both.

## 10. Blocked or not-run lanes

| Lane | Status | Exact requirement to run it |
|---|---|---|
| Live smoke `@SuggestedStocks` (DuckDuckGo, Brave, Google Finance) | not executed in this session (third-party site; opt-in) | Slava's decision to send automated traffic to those sites; then `mvn test -Plive-smoke` (headed Chrome, or `-Dgf.browser=chrome-headless`). Results are non-deterministic; a CAPTCHA or consent wall counts as a failed run and must not be bypassed. |
| Firefox / firefox-headless | not run | Firefox installed; `-Dgf.browser=firefox-headless` with the UI lane |
| `FailedTestRunner` | not run | A previous failed Cucumber run that writes `target/rerun.txt` |
| Live LLM explainer / rubric judge (Task 2) | not run — awaiting Slava's approval for model spend | Slava's approval, a model client (none is bundled), and `AI_EVAL_LIVE=1` with provider, exact model id, `AI_EVAL_MAX_CALLS` ≤ 50, `AI_EVAL_MAX_TOKENS` ≤ 4000 |
| GitHub Actions `offline-quality.yml` | added, validated locally (syntax/commands), not yet run remotely | Slava pushes the branch |

## 11. Independent review (after `7e319a5`)

An independent review ran probes against the branch at `7e319a5` and reported 13 items. The data-gate and build
items are fixed here; the explanation items are described in `docs/feature/grounded-explanation-layer.md`.

| Item | Problem shown by the probe | Fix | Regression test |
|---|---|---|---|
| R-07 | a value that rounds to zero broke the sign rule (`+0.01` / `0.00%` / "up" gave 2 `SIGN_MISMATCH`; UI `0.00%` vs feed `0.004` gave `SIGN_MISMATCH`) | zero at the displayed precision is compatible with either sign | `PostReviewDataGateTest` |
| R-08 | only the sign of change % was compared: UI `+2.20%` vs feed `+0.68%` passed | `CHANGE_MISMATCH` when change % differs by more than `percent_tolerance` (0.05 points) or, in the same currency, the change differs by more than `price_tolerance` (0.01); both are case policy values; skipped when the signs already disagree (that is `SIGN_MISMATCH`) | `PostReviewDataGateTest`, drift case in `PortfolioDataValidatorTest` |
| R-09 | `AsOfDateParser` used JDK month names; on JDK 18 en-GB `4 Sep 2026` was unparseable ("Sept") | explicit English month table, both "Sep" and "Sept" accepted; the unit lane runs on JDK 18 and JDK 17 | `PostReviewDataGateTest` |
| R-10 | a blank watchlist currency silently skipped the currency check; empty watchlist + empty snapshot passed; a page without `<html lang>` was read as en-US silently | `MISSING_EXPECTED_CURRENCY`, `UNKNOWN_CURRENCY` (not an upper-case ISO code), `EMPTY_INPUT`, and `ASSUMED_LOCALE` recorded in the capture | `PostReviewDataGateTest`, UI scenario 9 |
| R-11 | a lane that selected zero tests was green; `ArchitectureTest` missed `Clock`, `LocalDateTime.now`, `getenv` | `failIfNoTests` (all profiles), CI test-count floors, wider architecture bans (H9) | `ArchitectureTest`, `check_test_counts.py` |

Other changes in the same fixes: `MoneyParser` and `LocaleNumberParser` accept every Unicode dash or minus as a
minus sign, and an implied previous close of zero or less is `INCONSISTENT_CHANGE`. Not changed, by design: a feed
ticker that is not on the watchlist is not a finding (the feed is a reference); textual months are supported for
English locales only (a de-DE textual month stays unparseable, and the de-DE fixture uses numeric dates).

