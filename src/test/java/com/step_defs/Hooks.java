package com.step_defs;

import com.utilities.Driver;
import com.utilities.LiveSmokeGuard;
import io.cucumber.java.After;
import io.cucumber.java.Before;
import io.cucumber.java.Scenario;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;

public class Hooks {

    /**
     * The opt-in check sits in the same hook, before the browser starts: Cucumber still runs the remaining
     * before hooks after one fails, so a separate guard hook would not stop the browser (verified, see
     * docs/quality/coverage-audit.md).
     */
    @Before
    public void setUp(Scenario scenario){
        if (scenario.getSourceTagNames().contains("@SuggestedStocks")) {
            LiveSmokeGuard.requireOptIn();
        }
        Driver.getDriver();
    }

    @After
    public void teardownScenario(Scenario scenario) {
        // Baseline called Driver.getDriver() here, which started a brand-new browser when setup had failed.
        if (scenario.isFailed() && Driver.isActive()) {
            byte[] screenshot = ((TakesScreenshot) Driver.getDriver()).getScreenshotAs(OutputType.BYTES);
            scenario.attach(screenshot, "image/png", scenario.getName());
        }
        Driver.closeDriver();
    }
}
