package com.utilities;


import org.junit.Assert;
import org.openqa.selenium.*;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import java.util.*;


public class BrowserUtils {

    private static final Map<String, String> searchEngineEnv = new HashMap<>();

    /** Explicit-wait timeout (seconds) used instead of the baseline's fixed Thread.sleep calls. */
    static final long WAIT_SECONDS = Long.getLong("gf.wait.seconds", 15L);

    // Initializes the search engine environment mapping at the start of the program.
    // This static block puts search engine parameters taken from Scenario Outline Examples as keys
    // and property parameters as values.
    static {
        searchEngineEnv.put("DuckDuckGo", "env1");
        searchEngineEnv.put("Brave", "env2");
    }

    /**
     * Sets the system property to the URL of a specified search engine and navigates to that URL.
     * The method retrieves the search engine URL from the {@code searchEngineEnv} map using the provided
     * {@code searchEngine} name as the key.
     * This URL is then fetched from the {@code config.properties} file.
     * @param searchEngine The name of the search engine retrieved from Scenario Outline Examples
     */
    public static void getSearchEngine(String searchEngine) {
        String env = searchEngineEnv.get(searchEngine);
        if (env == null) {
            throw new IllegalArgumentException("Unknown search engine '" + searchEngine + "'; known: " + searchEngineEnv.keySet());
        }
        LiveSmokeGuard.requireOptIn(); // third-party site: second line of defence after the Hooks check
        System.setProperty("currEnv", env);
        Driver.getDriver().get(ConfigurationReader.getProperty(env));
    }

    /**
     * Asserts the current page title equals the expected title. Waits (explicitly, up to gf.wait.seconds)
     * for the title instead of relying on a preceding fixed sleep, then asserts with expected vs actual.
     * @param driver The WebDriver for page access.
     * @param expectedTitle The title expected to match the current page's title.
     */
    public static void verifyTitle(WebDriver driver, String expectedTitle){
        try {
            new WebDriverWait(driver, WAIT_SECONDS).until(ExpectedConditions.titleIs(expectedTitle));
        } catch (TimeoutException ignored) {
            // fall through: the assertion below reports expected vs actual
        }
        String actualTitle = driver.getTitle();
        Assert.assertEquals("page title", expectedTitle, actualTitle);
    }

    /** Waits until the element is clickable and returns it. */
    public static WebElement waitForClickable(WebElement element) {
        return new WebDriverWait(Driver.getDriver(), WAIT_SECONDS).until(ExpectedConditions.elementToBeClickable(element));
    }

    /**
     * Waits until a (PageFactory, re-locating) element list is non-empty; fails with a named assertion otherwise.
     */
    public static List<WebElement> waitForNonEmpty(List<WebElement> elements, String what) {
        try {
            new WebDriverWait(Driver.getDriver(), WAIT_SECONDS).until(d -> !elements.isEmpty());
        } catch (TimeoutException e) {
            Assert.fail("No " + what + " found within " + WAIT_SECONDS + "s");
        }
        return elements;
    }

    /**
     * Pauses execution for a specified duration.
     * @param seconds Duration in seconds for the pause. Converts to milliseconds for Thread.sleep.
     * @deprecated fixed sleeps made every live scenario wait 17 s and still raced slow pages; use the explicit
     * waits above. Kept for source compatibility; no framework code calls it any more.
     */
    @Deprecated
    public static void waitFor(int seconds) {
        try {
            Thread.sleep(seconds * 1000L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
