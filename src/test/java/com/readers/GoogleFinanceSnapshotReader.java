package com.readers;

import com.pages.GoogleFinance;
import com.portfolio.dq.model.MarketSnapshot;
import com.portfolio.dq.model.RawQuote;
import com.portfolio.dq.model.SourceKind;
import com.portfolio.dq.model.SourceRef;
import com.utilities.Driver;
import org.openqa.selenium.By;
import org.openqa.selenium.WebElement;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/**
 * Page-reading layer: uses the preserved {@link GoogleFinance} page object to turn the rendered suggestions
 * section into a typed {@link MarketSnapshot} of displayed strings. It does no parsing and no comparison; that is
 * the job of the browser-free {@code com.portfolio.dq} module.
 */
public final class GoogleFinanceSnapshotReader {

    public static final String READER_ID = "com.readers.GoogleFinanceSnapshotReader";

    /** Locale used to read a page that declares none (recorded as an assumption on the snapshot). */
    public static final String DEFAULT_LOCALE = "en-US";

    public MarketSnapshot capture() {
        GoogleFinance page = new GoogleFinance();
        String file = sourceName(Driver.getDriver().getCurrentUrl());
        String locale = blankToNull(page.htmlRoot.getAttribute("lang"));
        WebElement section = page.suggestionSection.isEmpty() ? null : page.suggestionSection.get(0);
        String snapshotId = section == null ? null : blankToNull(section.getAttribute("data-snapshot-id"));
        if (snapshotId == null) {
            snapshotId = "UI-LIVE";
        }
        String metaRowId = section == null ? null : blankToNull(section.getAttribute("data-meta-row-id"));
        if (metaRowId == null) {
            metaRowId = snapshotId + "-00";
        }
        String asOf = page.asOfLabels.isEmpty() ? null : page.asOfLabels.get(0).getText();

        List<RawQuote> rows = new ArrayList<>();
        List<WebElement> rowElements = page.getSuggestionRows();
        for (int i = 0; i < rowElements.size(); i++) {
            WebElement row = rowElements.get(i);
            String rowId = blankToNull(row.getAttribute("data-row-id"));
            String locator = rowId == null ? "suggestion row " + (i + 1) : "[data-row-id='" + rowId + "']";
            if (rowId == null) {
                rowId = String.format("%s-%02d", snapshotId, i + 1);
            }
            WebElement pct = first(row, GoogleFinance.ROW_CHANGE_PERCENT);
            rows.add(new RawQuote(rowId,
                    text(row, GoogleFinance.ROW_SYMBOL),
                    text(row, GoogleFinance.ROW_NAME),
                    text(row, GoogleFinance.ROW_PRICE),
                    null,
                    text(row, GoogleFinance.ROW_CHANGE),
                    pct == null ? null : pct.getText(),
                    pct == null ? null : blankToNull(pct.getAttribute("data-direction")),
                    new SourceRef(file, locator)));
        }
        // Without <html lang> the number and date format is unknown. en-US is used to read the page, and the
        // snapshot records that this was an assumption, so the validator reports it (ASSUMED_LOCALE) instead of
        // presenting the parsed values as facts.
        return new MarketSnapshot(snapshotId, SourceKind.UI_HTML_CAPTURE, metaRowId,
                locale == null ? DEFAULT_LOCALE : locale, asOf, rows,
                new SourceRef(file, "[aria-labelledby='smart-watchlist-title']"),
                locale == null ? List.of(MarketSnapshot.ASSUMED_LOCALE) : List.of());
    }

    private static WebElement first(WebElement row, By by) {
        List<WebElement> found = row.findElements(by);
        return found.isEmpty() ? null : found.get(0);
    }

    private static String text(WebElement row, By by) {
        WebElement e = first(row, by);
        return e == null ? null : e.getText();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    static String sourceName(String url) {
        try {
            URI uri = URI.create(url);
            if ("file".equals(uri.getScheme())) {
                String path = uri.getPath();
                return path.substring(path.lastIndexOf('/') + 1);
            }
            return uri.getHost() == null ? url : uri.getHost();
        } catch (IllegalArgumentException e) {
            return url;
        }
    }
}
