package com.step_defs;

import com.pages.GoogleFinance;
import com.portfolio.dq.io.CaseFixture;
import com.portfolio.dq.io.CaseLoader;
import com.portfolio.dq.io.SnapshotJsonWriter;
import com.portfolio.dq.model.MarketSnapshot;
import com.portfolio.dq.model.RawQuote;
import com.portfolio.dq.validate.TickerMembership;
import com.portfolio.dq.validate.ValidationReport;
import com.readers.GoogleFinanceSnapshotReader;
import com.utilities.Driver;
import com.utilities.PageUtils;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.junit.Assert;
import org.openqa.selenium.WebElement;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Steps for the offline UI snapshot lane: synthetic local pages only (file://), never a third-party site.
 */
public class OfflineSnapshotStepDefs {

    private CaseFixture fixture;
    private String pageName;
    private MarketSnapshot captured;

    @Given("the synthetic snapshot page for case {string} is open")
    public void the_synthetic_snapshot_page_for_case_is_open(String caseId) {
        fixture = CaseLoader.load(CaseLoader.fixturesRoot(), caseId);
        pageName = caseId;
        open(fixture.uiHtml());
    }

    @Given("the synthetic UI-only page {string} is open")
    public void the_synthetic_ui_only_page_is_open(String name) {
        fixture = null;
        pageName = name;
        open(CaseLoader.fixturesRoot().resolve("ui-only").resolve(name));
    }

    @Given("the expected watchlist workbook is {string}")
    public void the_expected_watchlist_workbook_is(String relativePath) {
        Path workbook = CaseLoader.fixturesRoot().resolve(relativePath);
        Assert.assertTrue("workbook fixture exists: " + workbook, Files.isRegularFile(workbook));
        System.setProperty("gf.watchlist.xlsx", workbook.toString());
    }

    @When("the page-reading layer captures the suggestions section")
    public void the_page_reading_layer_captures_the_suggestions_section() {
        captured = new GoogleFinanceSnapshotReader().capture();
        SnapshotJsonWriter.write(captured, "snapshot.html", GoogleFinanceSnapshotReader.READER_ID,
                Paths.get("target", "ui-snapshot", pageName + ".capture.json"));
    }

    @Then("the capture equals the checked-in golden capture")
    public void the_capture_equals_the_checked_in_golden_capture() {
        String expected = SnapshotJsonWriter.toJson(fixture.uiCapture(), "snapshot.html", GoogleFinanceSnapshotReader.READER_ID);
        String actual = SnapshotJsonWriter.toJson(captured, "snapshot.html", GoogleFinanceSnapshotReader.READER_ID);
        Assert.assertEquals("typed capture of " + fixture.uiHtml() + " vs golden ui-capture.json", expected, actual);
    }

    @Then("the legacy suggested-stocks locator returns the same tickers as the capture")
    public void the_legacy_suggested_stocks_locator_returns_the_same_tickers_as_the_capture() {
        List<String> legacy = new ArrayList<>();
        for (WebElement e : new GoogleFinance().getSuggestedStocks()) {
            legacy.add(e.getText());
        }
        List<String> typed = captured.rows().stream().map(RawQuote::symbol).collect(Collectors.toList());
        Assert.assertEquals("legacy suggestedStocks locator vs typed capture", typed, legacy);
    }

    @Then("the data-quality verdict is {string} with error codes {string}")
    public void the_data_quality_verdict_is_with_error_codes(String verdict, String codes) {
        ValidationReport report = fixture.validateWith(captured);
        Assert.assertEquals(report.summaryLine(), verdict, report.verdict().name());
        Assert.assertEquals(report.summaryLine(), csv(codes), report.errorCodes());
    }

    @Then("the capture records the assumption {string}")
    public void the_capture_records_the_assumption(String assumption) {
        Assert.assertEquals("assumptions recorded by the page-reading layer", List.of(assumption), captured.assumptions());
    }

    @Then("validated against case {string}, the verdict is {string} with error codes {string}")
    public void validated_against_case_the_verdict_is_with_error_codes(String caseId, String verdict, String codes) {
        ValidationReport report = CaseLoader.load(CaseLoader.fixturesRoot(), caseId).validateWith(captured);
        Assert.assertEquals(report.summaryLine(), verdict, report.verdict().name());
        Assert.assertEquals(report.summaryLine(), csv(codes), report.errorCodes());
    }

    @Then("the repaired legacy membership step finds every expected ticker")
    public void the_repaired_legacy_membership_step_finds_every_expected_ticker() {
        TickerMembership m = PageUtils.identifySuggestedStocks(true);
        Assert.assertEquals("missing expected tickers", Collections.emptyList(), m.missing());
        Assert.assertFalse("present tickers", m.present().isEmpty());
    }

    @Then("the repaired legacy positive-dynamic step reports positive movers {string}")
    public void the_repaired_legacy_positive_dynamic_step_reports_positive_movers(String movers) {
        Assert.assertEquals(csv(movers), PageUtils.identifySuggestedStocksPositiveDynamic());
    }

    @Then("the legacy positive-dynamic locator returns {string}")
    public void the_legacy_positive_dynamic_locator_returns(String symbols) {
        List<String> legacy = new ArrayList<>();
        for (WebElement e : new GoogleFinance().getPositiveDynamicStocks()) {
            legacy.add(e.getText());
        }
        Collections.sort(legacy);
        Assert.assertEquals("legacy positiveDynamicStocks locator", csv(symbols), legacy);
    }

    @Then("the repaired legacy positive-dynamic step fails mentioning {string}")
    public void the_repaired_legacy_positive_dynamic_step_fails_mentioning(String symbol) {
        AssertionError e = Assert.assertThrows(AssertionError.class, PageUtils::identifySuggestedStocksPositiveDynamic);
        Assert.assertTrue("assertion message names " + symbol + ": " + e.getMessage(), e.getMessage().contains(symbol));
        System.out.println("Detected as expected: " + e.getMessage());
    }

    @After("@offline-snapshot")
    public void clearOverrides() {
        System.clearProperty("gf.watchlist.xlsx");
    }

    private static void open(Path html) {
        Assert.assertTrue("synthetic page exists: " + html, Files.isRegularFile(html));
        String url = html.toAbsolutePath().normalize().toUri().toString();
        Driver.getDriver().get(url);
        Assert.assertTrue("offline lane stays on file:// (was " + Driver.getDriver().getCurrentUrl() + ")",
                Driver.getDriver().getCurrentUrl().startsWith("file:"));
    }

    private static List<String> csv(String s) {
        if (s == null || s.isBlank()) {
            return Collections.emptyList();
        }
        List<String> out = new ArrayList<>(Arrays.asList(s.split("\\s*,\\s*")));
        Collections.sort(out);
        return out;
    }
}
