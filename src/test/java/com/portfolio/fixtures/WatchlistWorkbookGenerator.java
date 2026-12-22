package com.portfolio.fixtures;

import com.portfolio.dq.io.WatchlistCsvReader;
import com.portfolio.dq.model.WatchlistRow;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Regenerates the controlled Excel fixture from its CSV twin. The added_on column is written as real Excel date
 * cells with a display format ("dd-mmm-yyyy") that differs from ISO on purpose: the reader must not depend on
 * how a cell is displayed. Header "Symbol" keeps the legacy StocksMapping column name working.
 *
 * <pre>mvn -q test-compile exec:java -Dexec.classpathScope=test \
 *   -Dexec.mainClass=com.portfolio.fixtures.WatchlistWorkbookGenerator</pre>
 */
public final class WatchlistWorkbookGenerator {

    static final Path CSV = Paths.get("fixtures/portfolio-dq/v1/watchlists/watchlist-synthetic.csv");
    static final Path XLSX = Paths.get("fixtures/portfolio-dq/v1/watchlists/watchlist-synthetic.xlsx");

    private WatchlistWorkbookGenerator() {
    }

    public static void main(String[] args) throws Exception {
        List<WatchlistRow> rows = WatchlistCsvReader.read(CSV);
        try (XSSFWorkbook wb = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(XLSX)) {
            Sheet sheet = wb.createSheet("Suggested");
            CellStyle dateStyle = wb.createCellStyle();
            dateStyle.setDataFormat(wb.getCreationHelper().createDataFormat().getFormat("dd-mmm-yyyy"));
            Row header = sheet.createRow(0);
            String[] names = {"row_id", "Symbol", "currency", "added_on"};
            for (int i = 0; i < names.length; i++) {
                header.createCell(i).setCellValue(names[i]);
            }
            for (int i = 0; i < rows.size(); i++) {
                WatchlistRow r = rows.get(i);
                Row row = sheet.createRow(i + 1);
                row.createCell(0).setCellValue(r.rowId());
                row.createCell(1).setCellValue(r.symbol());
                row.createCell(2).setCellValue(r.expectedCurrency());
                Cell date = row.createCell(3);
                date.setCellValue((double) ChronoUnit.DAYS.between(LocalDate.of(1899, 12, 30), r.addedOn()));
                date.setCellStyle(dateStyle);
            }
            for (int i = 0; i < names.length; i++) {
                sheet.autoSizeColumn(i);
            }
            wb.write(out);
        }
        System.out.println("wrote " + XLSX + " (" + rows.size() + " rows)");
    }
}
