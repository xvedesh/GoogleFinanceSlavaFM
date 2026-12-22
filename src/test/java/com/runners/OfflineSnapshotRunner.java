package com.runners;

import io.cucumber.junit.Cucumber;
import io.cucumber.junit.CucumberOptions;
import org.junit.runner.RunWith;

/**
 * Offline UI snapshot lane: the preserved page object against synthetic local HTML (file://) in headless Chrome.
 * Run with: mvn test -Pui-snapshot
 */
@RunWith(Cucumber.class)
@CucumberOptions(
        plugin = {
                "pretty",
                "json:target/cucumber-offline/cucumber.json",
                "html:target/cucumber-offline/cucumber-report.html",
                "junit:target/cucumber-offline/junit-report.xml"
        },
        features = "src/test/resources/features/offline",
        glue = "com/step_defs",
        monochrome = true,
        tags = "@offline-snapshot"
)
public class OfflineSnapshotRunner {
}
