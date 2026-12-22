package com.utilities;

import com.mapping.StocksMapping;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Browser-free regression tests for the repaired legacy utilities (no driver is ever started here). */
class LegacyUtilitiesTest {

    @BeforeEach
    @AfterEach
    void clear() {
        System.clearProperty("gf.watchlist.xlsx");
        System.clearProperty("BROWSER");
        System.clearProperty("env1");
        System.clearProperty(LiveSmokeGuard.PROPERTY);
    }

    @Test
    void excelUtilNoLongerReturnsTheHeaderAsData() {
        List<Map<String, String>> rows = new ExcelUtil(StocksMapping.DEFAULT_WORKBOOK, "Suggested").getDataList();
        assertEquals(6, rows.size(), "baseline returned 7 rows: the header 'Symbol' was the first data row");
        assertFalse(rows.stream().anyMatch(r -> "Symbol".equals(r.get("Symbol"))));
    }

    @Test
    void legacyWatchlistKeepsItsSixSymbols() {
        assertEquals(List.of("BABA", "MSFT", "TSLA", "F", "INDEX", "NXST"), StocksMapping.getExpectedSymbols());
        assertEquals(6, StocksMapping.getExpectedStocksToSet().size());
    }

    @Test
    void workbookIsConfigurableAndDatesAreFormattedDeterministically() {
        System.setProperty("gf.watchlist.xlsx", "fixtures/portfolio-dq/v1/watchlists/watchlist-synthetic.xlsx");
        assertEquals(List.of("SYN-ALFA", "SYN-BRVO", "SYN-CHRL", "SYN-DLTA", "SYN-ECHO", "SYN-FXTR"),
                StocksMapping.getExpectedSymbols());
        Map<String, String> first = StocksMapping.getExcelData().get(0);
        assertEquals("01-Oct-2026", first.get("added_on"), "legacy util shows the cell's display format (US month names)");
    }

    @Test
    void missingSheetFailsClearly() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> new ExcelUtil(StocksMapping.DEFAULT_WORKBOOK, "Nope"));
        assertTrue(e.getMessage().contains("No sheet 'Nope'"));
    }

    @Test
    void configurationCanBeOverriddenWithoutEditingTheFile() {
        assertEquals("https://duckduckgo.com/", ConfigurationReader.getProperty("env1"));
        System.setProperty("env1", "https://search.example.test/");
        assertEquals("https://search.example.test/", ConfigurationReader.getProperty("env1"));
    }

    @Test
    void browserSystemPropertyIsHonouredAndUnknownBrowsersFailBeforeAnyDriverStarts() {
        System.setProperty("BROWSER", "netscape");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, Driver::getDriver,
                "baseline threw NullPointerException here because -DBROWSER left the field null");
        assertTrue(e.getMessage().contains("Unsupported browser 'netscape'"));
        assertFalse(Driver.isActive());
    }

    @Test
    void liveSmokeIsOptIn() {
        System.clearProperty(LiveSmokeGuard.PROPERTY);
        IllegalStateException e = assertThrows(IllegalStateException.class, LiveSmokeGuard::requireOptIn);
        assertTrue(e.getMessage().contains("Live smoke is opt-in"));
        System.setProperty(LiveSmokeGuard.PROPERTY, "true");
        LiveSmokeGuard.requireOptIn();
    }

    @Test
    void unknownSearchEngineIsRejectedBeforeNavigation() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> BrowserUtils.getSearchEngine("Bing"));
        assertTrue(e.getMessage().contains("Unknown search engine 'Bing'"));
    }

    @Test
    void currentPageRequiresAnEnvironment() {
        System.clearProperty("currEnv");
        assertThrows(IllegalStateException.class, PageUtils::getCurrentPage);
    }
}
