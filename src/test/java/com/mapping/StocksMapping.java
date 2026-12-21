package com.mapping;

import com.utilities.ExcelUtil;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class StocksMapping {

    /** Default (unchanged) expected-stocks workbook; override with -Dgf.watchlist.xlsx=... / -Dgf.watchlist.sheet=... */
    public static final String DEFAULT_WORKBOOK = "src/test/resources/Stocks.xlsx";
    public static final String DEFAULT_SHEET = "Suggested";

    /** Unique expected symbols (insertion order). Duplicates collapse here: use {@link #getExpectedSymbols()} to see them. */
    public static Set<String> getExpectedStocksToSet() {
        return new LinkedHashSet<>(getExpectedSymbols());
    }

    /** Every expected symbol in sheet order, duplicates kept, blanks skipped. */
    public static List<String> getExpectedSymbols() {
        List<String> symbols = new ArrayList<>();
        for (Map<String, String> stocksMap : getExcelData()) {
            String symbol = stocksMap.get("Symbol");
            if (symbol != null && !symbol.isBlank() && !symbol.equalsIgnoreCase("Symbol")) {
                symbols.add(symbol.strip());
            }
        }
        return symbols;
    }

    public static List<Map<String, String>> getExcelData() {
        ExcelUtil stocks = new ExcelUtil(workbookPath(), System.getProperty("gf.watchlist.sheet", DEFAULT_SHEET));
        return stocks.getDataList();
    }

    public static String workbookPath() {
        return System.getProperty("gf.watchlist.xlsx", DEFAULT_WORKBOOK);
    }
}
