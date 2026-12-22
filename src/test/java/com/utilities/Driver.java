package com.utilities;

import io.github.bonigarcia.wdm.WebDriverManager;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.firefox.FirefoxDriver;
import org.openqa.selenium.firefox.FirefoxOptions;

public class Driver {


    static String browser;

    /**
     * Driver binaries resolved by WebDriverManager are cached inside the project (not in the shared
     * ~/.cache/selenium) unless -Dgf.wdm.cache=... says otherwise.
     */
    static final String WDM_CACHE = System.getProperty("gf.wdm.cache", "target/webdrivermanager");

    private Driver() {
    }

    private static final InheritableThreadLocal<WebDriver> driverPool = new InheritableThreadLocal<>();

    /**
     * Retrieves the WebDriver from the pool, initializing it if necessary based on the system or configuration property.
     * This method supports multiple browsers including Chrome, Firefox, and their headless modes. If no browser is specified
     * via the BROWSER system property, it defaults to the browser specified in the 'config.properties' file.
     * The method ensures that only one instance of WebDriver is created per thread to avoid unwanted interactions between tests.
     *
     * Upon initialization, a headed browser window is maximized. For headless modes, the browser does not display a UI and
     * uses a fixed 1366x900 viewport, allowing tests to run in a headless environment like CI/CD pipelines.
     *
     * Note: this is a local driver pool (one local browser per thread). There is no RemoteWebDriver / Selenium Grid code.
     *
     * @return The WebDriver instance for the current thread.
     */
    public static WebDriver getDriver() {
        if (driverPool.get() == null) {
            // Baseline bug: when -DBROWSER was set, `browser` stayed null and the switch threw a NullPointerException.
            browser = System.getProperty("BROWSER");
            if (browser == null || browser.isBlank()) {
                browser = ConfigurationReader.getProperty("browser");
            }
            System.out.println("Browser: " + browser);
            switch (browser) {
                case "chrome":
                    setupChromeDriver();
                    driverPool.set(new ChromeDriver(new ChromeOptions().addArguments(extraChromeArgs())));
                    break;
                case "chrome-headless":
                    setupChromeDriver();
                    driverPool.set(new ChromeDriver(new ChromeOptions().setHeadless(true)
                            .addArguments("--window-size=1366,900", "--disable-dev-shm-usage")
                            .addArguments(extraChromeArgs())));
                    break;
                case "firefox":
                    setupFirefoxDriver();
                    driverPool.set((new FirefoxDriver()));
                    break;
                case "firefox-headless":
                    setupFirefoxDriver();
                    driverPool.set(new FirefoxDriver(new FirefoxOptions().setHeadless(true)));
                    break;
                default:
                    throw new IllegalArgumentException("Unsupported browser '" + browser
                            + "': use chrome, chrome-headless, firefox or firefox-headless");
            }
            if (!browser.endsWith("-headless")) {
                driverPool.get().manage().window().maximize();
            }
        }
        return driverPool.get();
    }

    /** Extra Chrome switches from -Dgf.chrome.args (comma-separated), e.g. --no-sandbox on a CI container. Empty by default. */
    static java.util.List<String> extraChromeArgs() {
        java.util.List<String> args = new java.util.ArrayList<>();
        for (String a : System.getProperty("gf.chrome.args", "").split(",")) {
            if (!a.isBlank()) {
                args.add(a.strip());
            }
        }
        return args;
    }

    /** True when the current thread already owns a browser (so teardown never starts one just to screenshot it). */
    public static boolean isActive() {
        return driverPool.get() != null;
    }

    /**
     * Baseline called clearDriverCache() before every driver start: that deleted the shared ~/.cache/selenium,
     * forced a network download for every scenario and could delete a binary another thread was starting.
     * An explicitly provided driver (-Dwebdriver.chrome.driver=..., e.g. CI's preinstalled chromedriver) skips
     * WebDriverManager entirely.
     */
    private static void setupChromeDriver() {
        if (System.getProperty("webdriver.chrome.driver") != null) {
            return;
        }
        WebDriverManager.chromedriver().cachePath(WDM_CACHE).resolutionCachePath(WDM_CACHE).setup();
    }

    private static void setupFirefoxDriver() {
        if (System.getProperty("webdriver.gecko.driver") != null) {
            return;
        }
        WebDriverManager.firefoxdriver().cachePath(WDM_CACHE).resolutionCachePath(WDM_CACHE).setup();
    }

    /**
     * Closes the current WebDriver instance and removes it from the driver pool.
     * This method ensures that the browser is properly shut down and the associated
     * WebDriver instance is cleaned up after tests are completed, preventing resource leaks.
     * It checks if there is an existing WebDriver instance in the current thread before attempting to quit and remove it,
     * ensuring safe and effective teardown of the test environment.
     */
    public static void closeDriver(){
        if(driverPool.get()!=null) {
            driverPool.get().quit();
            driverPool.remove();
        }
    }
}
