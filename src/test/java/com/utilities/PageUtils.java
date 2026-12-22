package com.utilities;

import com.Interfaces.GFPage;
import com.Interfaces.SearchPage;
import com.mapping.StocksMapping;
import com.pages.Brave;
import com.pages.DuckDuckGo;
import com.pages.GoogleFinance;
import com.portfolio.dq.model.MarketSnapshot;
import com.portfolio.dq.model.ParsedQuote;
import com.portfolio.dq.model.ParsedSnapshot;
import com.portfolio.dq.model.RawQuote;
import com.portfolio.dq.parse.SnapshotParser;
import com.portfolio.dq.validate.TickerMembership;
import com.readers.GoogleFinanceSnapshotReader;
import org.junit.Assert;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebElement;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

public class PageUtils {

    /**
     * Determines the current search page based on the system environment property.
     * Supports switching between the configured search engines (DuckDuckGo = env1, Brave = env2).
     *
     * @return The SearchPage instance corresponding to the current environment setting.
     * @throws IllegalStateException If the environment property is not set to a recognized value.
     */
    public static SearchPage getCurrentPage() {
        String env = System.getProperty("currEnv");
        if (env == null) {
            throw new IllegalStateException("Environment not recognized: currEnv is not set (open a search engine first)");
        }
        switch (env) {
            case "env1":
                return new DuckDuckGo();
            case "env2":
                return new Brave();
            default:
                throw new IllegalStateException("Environment not recognized: " + env);
        }
    }

    /**
     * Performs a search on the current search page using the provided query.
     * Clears the search field, enters the query, and submits the search form. Uses explicit waits
     * (the baseline slept a fixed 6 s here).
     *
     * @param gglFinance The search query to be submitted.
     */
    public static void gglFinanceSearch(String gglFinance) {
        SearchPage page = getCurrentPage();
        WebElement field = BrowserUtils.waitForClickable(page.getSearchField());
        field.clear();
        field.click();
        field.sendKeys(gglFinance + Keys.ENTER);
    }

    /**
     * Validates that the first search result matches the expected result (case-insensitive) and opens it.
     * The baseline used assertTrue(...equalsIgnoreCase(...)) with no message and threw IndexOutOfBounds when
     * there were no results; it now waits for results and reports expected vs actual.
     *
     * @param expectedFirstResult The expected text of the first search result.
     */
    public static void validateSearchResults(String expectedFirstResult) {
        SearchPage page = getCurrentPage();
        List<WebElement> allRes = BrowserUtils.waitForNonEmpty(page.getSearchResults(), "search results");
        WebElement firstRes = allRes.get(0);
        Assert.assertEquals("first search result (case-insensitive)",
                expectedFirstResult.strip().toLowerCase(Locale.ROOT), firstRes.getText().strip().toLowerCase(Locale.ROOT));
        firstRes.click();
    }

    /**
     * Identifies suggested stocks on the Google Finance page and compares them with the expected watchlist.
     * Baseline only printed the differences. Now asserted: the section rendered at least one symbol, and neither
     * the page nor the watchlist contains duplicates. Live suggestions are personalised, so membership itself is
     * reported, not asserted, unless -Dgf.membership=require-all (the offline lane asserts it exactly).
     */
    public static TickerMembership identifySuggestedStocks() {
        return identifySuggestedStocks("require-all".equals(System.getProperty("gf.membership", "report")));
    }

    public static TickerMembership identifySuggestedStocks(boolean requireAllExpected) {
        GFPage page = new GoogleFinance();
        BrowserUtils.waitForNonEmpty(page.getSuggestedStocks(), "ticker symbols in the 'You may be interested in' section");
        MarketSnapshot snapshot = new GoogleFinanceSnapshotReader().capture();
        List<String> observed = symbols(snapshot);
        Assert.assertFalse("'You may be interested in' section rendered no ticker symbols", observed.isEmpty());

        TickerMembership m = TickerMembership.compare(StocksMapping.getExpectedSymbols(), observed);
        System.out.println("Ticker membership vs " + StocksMapping.workbookPath() + ": " + m);
        Assert.assertTrue("duplicate tickers in the suggestions section: " + m.duplicateObserved(), m.duplicateObserved().isEmpty());
        Assert.assertTrue("duplicate tickers in the expected watchlist: " + m.duplicateExpected(), m.duplicateExpected().isEmpty());
        if (requireAllExpected) {
            Assert.assertTrue("expected tickers missing from the suggestions section: " + m.missing(), m.missing().isEmpty());
        }
        return m;
    }

    /**
     * Identifies stocks with a positive dynamic. Baseline printed the '+' locator's matches. Now asserted:
     * (1) every ticker the legacy '+' locator returns is inside the suggestions section, and (2) every such ticker
     * has a parsed change % greater than zero (a '+' anywhere in the row is not proof of a positive move).
     *
     * @return expected-watchlist tickers whose parsed change % is positive, sorted.
     */
    public static List<String> identifySuggestedStocksPositiveDynamic() {
        GFPage page = new GoogleFinance();
        List<String> legacyPositive = new ArrayList<>();
        for (WebElement element : page.getPositiveDynamicStocks()) {
            legacyPositive.add(TickerMembership.normalize(element.getText()));
        }
        MarketSnapshot snapshot = new GoogleFinanceSnapshotReader().capture();
        List<String> suggested = new ArrayList<>();
        for (String s : symbols(snapshot)) {
            suggested.add(TickerMembership.normalize(s));
        }
        List<String> outside = new ArrayList<>();
        for (String s : legacyPositive) {
            if (!suggested.contains(s)) {
                outside.add(s);
            }
        }
        Assert.assertTrue("positive-dynamic locator returned tickers outside the suggestions section: " + outside,
                outside.isEmpty());

        ParsedSnapshot parsed = SnapshotParser.parse(snapshot);
        List<String> notPositive = new ArrayList<>();
        List<String> expected = new ArrayList<>();
        for (String s : StocksMapping.getExpectedSymbols()) {
            expected.add(TickerMembership.normalize(s));
        }
        TreeSet<String> positiveExpected = new TreeSet<>();
        for (ParsedQuote q : parsed.quotes()) {
            String symbol = TickerMembership.normalize(q.symbol());
            if (!q.changePercent().isOk()) {
                continue; // cannot be verified for this row (e.g. no % shown); reported by the validator, not here
            }
            boolean positive = q.changePercent().value().signum() > 0;
            if (legacyPositive.contains(symbol) && !positive) {
                notPositive.add(symbol + " " + q.changePercent().value().toPlainString() + "%");
            }
            if (positive && expected.contains(symbol)) {
                positiveExpected.add(symbol);
            }
        }
        Assert.assertTrue("legacy '+' classification disagrees with the parsed change %: " + notPositive,
                notPositive.isEmpty());
        System.out.println("Expected tickers with a positive daily change: " + positiveExpected);
        return new ArrayList<>(positiveExpected);
    }

    static List<String> symbols(MarketSnapshot snapshot) {
        List<String> out = new ArrayList<>();
        for (RawQuote q : snapshot.rows()) {
            if (q.symbol() != null && !q.symbol().isBlank()) {
                out.add(q.symbol().strip());
            }
        }
        return out;
    }
}
