@offline-snapshot
Feature: Offline UI snapshot lane - the preserved Google Finance page object reads synthetic local pages
  Synthetic HTML fixtures from fixtures/portfolio-dq/v1 are opened via file:// in headless Chrome.
  No third-party site is contacted. Tickers and prices are fictional.

  Scenario Outline: The page-reading layer turns <case> into the golden typed capture and the expected verdict
    Given the synthetic snapshot page for case "<case>" is open
    When the page-reading layer captures the suggestions section
    Then the capture equals the checked-in golden capture
    And the legacy suggested-stocks locator returns the same tickers as the capture
    And the data-quality verdict is "<verdict>" with error codes "<error codes>"

    Examples:
      | case                      | verdict | error codes                                                 |
      | fresh-2026-12-18          | PASS    |                                                             |
      | fresh-de-DE-2026-12-18    | PASS    |                                                             |
      | stale-mismatch-2026-12-04 | FAIL    | CURRENCY_MISMATCH,SIGN_MISMATCH,STALE_SNAPSHOT              |
      | missing-data-2026-12-18   | FAIL    | DUPLICATE_TICKER,MISSING_AS_OF,MISSING_CHANGE,MISSING_PRICE |
      | sign-error-2026-12-18     | FAIL    | SIGN_MISMATCH,SIGN_MISMATCH                                 |

  Scenario: Repaired legacy steps assert membership and positive movers instead of printing them
    Given the expected watchlist workbook is "watchlists/watchlist-synthetic.xlsx"
    And the synthetic snapshot page for case "fresh-2026-12-18" is open
    Then the repaired legacy membership step finds every expected ticker
    And the repaired legacy positive-dynamic step reports positive movers "SYN-ALFA,SYN-CHRL"

  Scenario: The legacy positive-dynamic XPath is not scoped to the suggestions section
    Given the synthetic UI-only page "scope-leak.html" is open
    Then the legacy positive-dynamic locator returns "SYN-ALFA,SYN-IDXA"
    And the repaired legacy positive-dynamic step fails mentioning "SYN-IDXA"

  Scenario: The legacy '+' text classification marks a falling ticker as positive
    Given the expected watchlist workbook is "watchlists/watchlist-synthetic.xlsx"
    And the synthetic snapshot page for case "sign-error-2026-12-18" is open
    Then the legacy positive-dynamic locator returns "SYN-ALFA,SYN-BRVO,SYN-CHRL,SYN-FXTR"
    And the repaired legacy positive-dynamic step fails mentioning "SYN-BRVO"

  # Added after review (R-10): a page without <html lang> is read as en-US, and that assumption is reported.
  Scenario: A page that declares no locale is captured with the assumption recorded and fails the gate
    Given the synthetic UI-only page "no-lang.html" is open
    When the page-reading layer captures the suggestions section
    Then the capture records the assumption "locale"
    And validated against case "fresh-2026-12-18", the verdict is "FAIL" with error codes "ASSUMED_LOCALE"
