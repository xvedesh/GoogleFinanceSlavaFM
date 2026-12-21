package com.pages;

import com.Interfaces.GFPage;
import com.utilities.Driver;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.FindBy;
import org.openqa.selenium.support.PageFactory;

import java.util.List;

public class GoogleFinance implements GFPage {

    public GoogleFinance() {
        PageFactory.initElements(Driver.getDriver(), this);
    }

    // ---- legacy locators (unchanged) ----

    @FindBy(xpath = "//*[@aria-labelledby='smart-watchlist-title']//div[contains(@class, 'COaKTb')]")
    public List<WebElement> suggestedStocks;

    /** Not scoped to the suggestions section, and '+' anywhere in a row counts (see docs/quality/coverage-audit.md). */
    @FindBy(xpath = "//span[contains(text(), '+')]/ancestor::div[contains(@class, 'SxcTic')]/descendant::div[@class='COaKTb']")
    public List<WebElement> positiveDynamicStocks;

    // ---- added for the typed page-reading layer (com.readers.GoogleFinanceSnapshotReader) ----

    /** The suggestions region itself. */
    @FindBy(xpath = "//*[@aria-labelledby='smart-watchlist-title']")
    public List<WebElement> suggestionSection;

    /** One element per suggestion row, scoped to the suggestions region. */
    @FindBy(xpath = "//*[@aria-labelledby='smart-watchlist-title']//div[contains(@class, 'SxcTic')]")
    public List<WebElement> suggestionRows;

    /** As-of label. Repo-defined hook present on the synthetic snapshots; absent on unknown pages. */
    @FindBy(xpath = "//*[@data-qa='as-of']")
    public List<WebElement> asOfLabels;

    @FindBy(tagName = "html")
    public WebElement htmlRoot;

    /** Row-relative locators. The symbol locator is the legacy one; the others are repo-defined data-qa hooks. */
    public static final By ROW_SYMBOL = By.xpath(".//div[contains(@class, 'COaKTb')]");
    public static final By ROW_NAME = By.xpath(".//*[@data-qa='name']");
    public static final By ROW_PRICE = By.xpath(".//*[@data-qa='price']");
    public static final By ROW_CHANGE = By.xpath(".//*[@data-qa='change']");
    /** data-qa hook first; falls back to the first span showing a '%' (best effort, unverified on live pages). */
    public static final By ROW_CHANGE_PERCENT = By.xpath(".//*[@data-qa='change-percent'] | .//span[contains(text(), '%')]");

    @Override
    public List<WebElement> getSuggestedStocks() {
        return suggestedStocks;
    }

    @Override
    public List<WebElement> getPositiveDynamicStocks() {
        return positiveDynamicStocks;
    }

    public List<WebElement> getSuggestionRows() {
        return suggestionRows;
    }
}
