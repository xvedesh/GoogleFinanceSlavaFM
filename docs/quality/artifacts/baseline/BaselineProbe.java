import com.mapping.StocksMapping;
import com.utilities.ConfigurationReader;
import com.utilities.Driver;
import com.utilities.ExcelUtil;
import com.utilities.PageUtils;

import java.util.List;
import java.util.Map;

/** Exercises baseline (6df84b26) utilities without starting a browser or touching the network. */
public class BaselineProbe {
    static void probe(String name, Runnable r) {
        try {
            r.run();
        } catch (Throwable t) {
            System.out.println(name + " -> threw " + t.getClass().getName() + ": " + t.getMessage());
        }
    }

    public static void main(String[] args) {
        probe("G-EXCEL-HEADER", () -> {
            List<Map<String, String>> rows = new ExcelUtil("src/test/resources/Stocks.xlsx", "Suggested").getDataList();
            System.out.println("G-EXCEL-HEADER -> getDataList() size=" + rows.size() + ", first row=" + rows.get(0));
        });
        probe("G-MAPPING-SET", () -> System.out.println("G-MAPPING-SET -> getExpectedStocksToSet()=" + StocksMapping.getExpectedStocksToSet()));
        probe("G-CURRENV", () -> {
            System.clearProperty("currEnv");
            PageUtils.getCurrentPage();
        });
        probe("G-BROWSER-PROP", () -> {
            System.setProperty("BROWSER", "chrome-headless");
            Driver.getDriver();
        });
        probe("G-CONFIG-SWALLOW", () -> System.out.println("G-CONFIG-SWALLOW -> browser=" + ConfigurationReader.getProperty("browser")));
    }
}
