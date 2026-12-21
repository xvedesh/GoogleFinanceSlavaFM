# Scalable Page Object Model (POM) UI testing framework

This project is a scalable Page Object Model (POM) UI testing framework.
It verifies Google Finance search results across different search engines,
analyzes portfolios loaded from Excel files by comparing them with Google's suggested portfolios,
and identifies Google-suggested financial instruments with positive trends present in the loaded
portfolios.

> **Corrections (2026-12-21 audit):** earlier versions of this README said the framework "supports Selenium
> Grid in Docker Cloud" and has "parallel execution capabilities". The code has neither: `Driver` keeps one
> *local* browser per thread in a `driverPool` (`InheritableThreadLocal`), there is no `RemoteWebDriver`/Grid
> code, and the Surefire `parallel` settings had no effect under the JUnit Platform provider. Also, `mvn test`
> used to run **0 tests** and still report success. Details: [docs/quality/coverage-audit.md](docs/quality/coverage-audit.md).

## What is in the repository now

| Part | Where | What it does |
|---|---|---|
| Selenium POM + live scenarios (original) | `src/test/java/com/{pages,step_defs,utilities,mapping}`, `src/test/resources/features/Stocks.feature` | Search DuckDuckGo/Brave for Google Finance, open it, check the title, compare the "You may be interested in" tickers with `Stocks.xlsx`. The two helper steps now **assert** instead of printing. Opt-in only (third-party sites). |
| Page-reading layer | `com/readers/GoogleFinanceSnapshotReader` | Turns what the preserved page object reads into a typed snapshot (displayed strings, row ids, source locators). |
| Pure data-quality module (no browser) | `src/main/java/com/portfolio/dq` | Locale-aware parsing of numbers, money, dates; checks ticker membership, duplicates, missing data, sign, currency, staleness, UI-vs-feed reconciliation. Every finding cites fixture row ids. |
| Grounded explanation layer | `src/main/java/com/portfolio/explain` | Advisory explanations of the computed findings. Every ticker, date, number and currency in the text carries a marker of its evidence row; the verifier accepts an explanation only if each marked value matches that row exactly (with its sign) and fits the stated ticker, source and field, and if the text has none of the phrases on an advice/forecast deny-list. The deny-list and word lists have stated limits (negation, paraphrase and claims with no stated value are not understood). It never changes the verdict. Design: [docs/feature/grounded-explanation-layer.md](docs/feature/grounded-explanation-layer.md). |
| Synthetic fixtures | `fixtures/portfolio-dq/v1` | Self-made HTML pages, golden captures, JSON feeds, CSV/XLSX watchlists, labelled cases and replay explanations. Fictional `SYN-*` tickers; no real market data. |

## Prerequisites and platforms

- JDK 11 or newer (compiled with `release 11`). Verified locally with JDK 18.0.1.1 and JDK 17.0.11; CI uses Temurin 17.
- Maven 3.9.x on `PATH` (verified with 3.9.9). There is no Maven wrapper.
- For the browser lanes only: Google Chrome. Verified with Chrome 159 on Windows 11. WebDriverManager downloads the
  matching ChromeDriver from the official Chrome for Testing site into `target/webdrivermanager` (network access
  needed once). Or pass your own driver with `-Dwebdriver.chrome.driver=/path/to/chromedriver`.
- No credentials, API keys, accounts or paid services are needed for any offline command.

## Test lanes

| Lane | Command | Needs | Runs by default |
|---|---|---|---|
| Unit (parsers, validator, explanation verifier, legacy utilities) + JaCoCo | `mvn test` | JDK + Maven | yes |
| Offline UI snapshot: the POM reads synthetic local pages (`file://`) in headless Chrome | `mvn test -Pui-snapshot` | Chrome (driver resolved as above) | no |
| Offline demo | `mvn -q compile exec:java -Dexec.mainClass=com.portfolio.demo.DemoMain` | JDK + Maven | no |
| Seeded failures (must fail: shows both gates block a known bad input) | `mvn test -Pseeded-failure` | JDK + Maven | no |
| Live smoke: DuckDuckGo / Brave → Google Finance (original `Stocks.feature`) | `mvn test -Plive-smoke` | Chrome, internet, consent to automated traffic to those **third-party sites** | no |

Reports: `target/surefire-reports/`, `target/site/jacoco/` (unit lane), `target/site/jacoco-ui-snapshot/`,
`target/cucumber-offline/`, `target/ui-snapshot/*.capture.json`, `target/demo/scorecard.{json,md}`.

### Live smoke (opt-in)

The original scenarios drive real third-party sites. They are refused unless explicitly requested
(`-Plive-smoke` or `-Dgf.live.smoke=true`), so a plain `mvn test` or an IDE run never contacts them.
Results depend on personalised, changing content. A CAPTCHA or consent wall counts as a failed run and must not be
bypassed. Membership is reported, and asserted only with `-Dgf.membership=require-all`.
Headless: `mvn test -Plive-smoke -Dgf.browser=chrome-headless`.

### Configuration overrides (defaults unchanged)

| Property | Default | Purpose |
|---|---|---|
| `-Dgf.browser=` (Maven; passed to tests as `BROWSER`) | `chrome` (`chrome-headless` in the `ui-snapshot` profile); in an IDE run without Maven: `-DBROWSER=` or `browser` in `config.properties` | `chrome`, `chrome-headless`, `firefox`, `firefox-headless` |
| `-Dgf.config=` | `config.properties` | Alternative configuration file; any key can also be overridden with `-D<key>=` |
| `-Dgf.watchlist.xlsx=` / `-Dgf.watchlist.sheet=` | `src/test/resources/Stocks.xlsx` / `Suggested` | Expected watchlist workbook |
| `-Dgf.membership=` | `report` | `require-all` makes the live membership step fail when an expected ticker is not suggested |
| `-Dgf.wait.seconds=` | `15` | Explicit-wait timeout (replaces the former fixed sleeps) |
| `-Dgf.chrome.args=` | empty | Extra Chrome switches, comma-separated (CI uses `--no-sandbox`) |
| `-Dgf.fixtures.root=` | `fixtures/portfolio-dq/v1` | Fixture dataset root |
| `-Dgf.wdm.cache=` | `target/webdrivermanager` | Where WebDriverManager caches drivers (the shared `~/.cache/selenium` is no longer wiped) |

## Demo

Reviewer steps, expected output and artifacts: [docs/demo/DEMO.md](docs/demo/DEMO.md). The demo is offline and
synthetic. Explanations are **replay fixtures** written in this repository, not live model output.

## Live model lane (not run)

A live LLM explainer could be plugged in behind `ExplanationPromptBuilder` (labels are never in the prompt) and
`ExplanationVerifier`. Only bounded opt-in configuration exists (`AI_EVAL_LIVE=1`, `AI_EVAL_PROVIDER`,
`AI_EVAL_MODEL`, `AI_EVAL_MAX_CALLS` ≤ 50, `AI_EVAL_MAX_TOKENS` ≤ 4000). No model client is bundled, and no
credential variable is read. Status: not run — awaiting Slava's approval for model spend.

## CI

`.github/workflows/offline-quality.yml` runs the unit lane, the demo, the seeded-failure lane (which must fail for
the named reasons) and the headless UI snapshot lane on every push and pull request, and uploads the reports. A lane
that runs no tests fails (`failIfNoTests`), and a test-count floor (`.github/scripts/check_test_counts.py`) fails a
lane that runs fewer tests than expected. The
live smoke runs only on a manual dispatch with `run_live_smoke = true`, and only as a non-blocking job.
Status: added and validated locally (YAML parsed, every command run on JDK 17); not yet run remotely.
