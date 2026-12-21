package com.portfolio.dq.io;

import com.portfolio.dq.model.WatchlistRow;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WatchlistReadersTest {

    static final Path CSV = Paths.get("fixtures/portfolio-dq/v1/watchlists/watchlist-synthetic.csv");
    static final Path XLSX = Paths.get("fixtures/portfolio-dq/v1/watchlists/watchlist-synthetic.xlsx");

    @Test
    void csvRowsAreTypedAndTraceable() {
        List<WatchlistRow> rows = WatchlistCsvReader.read(CSV);
        assertEquals(6, rows.size());
        WatchlistRow first = rows.get(0);
        assertEquals("WL-01", first.rowId());
        assertEquals("SYN-ALFA", first.symbol());
        assertEquals("USD", first.expectedCurrency());
        assertEquals(LocalDate.of(2026, 10, 1), first.addedOn());
        assertEquals("watchlist-synthetic.csv#line 2", first.source().toString());
    }

    @Test
    void excelAndCsvTwinsProduceIdenticalRowsRegardlessOfJvmLocaleAndZone() {
        Locale locale = Locale.getDefault();
        TimeZone zone = TimeZone.getDefault();
        try {
            Locale.setDefault(Locale.GERMANY);
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"));
            List<WatchlistRow> xlsx = WatchlistExcelReader.read(XLSX, "Suggested");
            assertEquals(WatchlistCsvReader.read(CSV), xlsx, "date cells are displayed dd-mmm-yyyy but must read as ISO dates");
            assertEquals("watchlist-synthetic.xlsx#sheet Suggested row 2", xlsx.get(0).source().toString());
        } finally {
            Locale.setDefault(locale);
            TimeZone.setDefault(zone);
        }
    }

    @Test
    void csvQuotingBomAndBlankLines(@TempDir Path dir) throws Exception {
        Path f = dir.resolve("w.csv");
        Files.write(f, ("\uFEFFrow_id,symbol,currency\nR1,\"SYN-ALFA\",USD\n\nR2,\"SYN,\"\"Q\"\"\",\n").getBytes(StandardCharsets.UTF_8));
        List<WatchlistRow> rows = WatchlistCsvReader.read(f);
        assertEquals(2, rows.size());
        assertEquals("SYN,\"Q\"", rows.get(1).symbol());
        assertNull(rows.get(1).expectedCurrency());
        assertEquals("w.csv#line 4", rows.get(1).source().toString());
    }

    @Test
    void malformedCsvFailsWithFileAndLine(@TempDir Path dir) throws Exception {
        assertCsvError(dir, "row_id,symbol,price\nR1,SYN-ALFA,1\n", "unknown column 'price'");
        assertCsvError(dir, "symbol\nSYN-ALFA\n", "missing required column 'row_id'");
        assertCsvError(dir, "row_id,symbol\n,SYN-ALFA\n", "line 2: row_id is required");
        assertCsvError(dir, "row_id,symbol,currency\nR1,SYN-ALFA,usd\n", "is not an ISO-4217 code");
        assertCsvError(dir, "row_id,symbol,added_on\nR1,SYN-ALFA,12/01/2026\n", "is not an ISO date");
        assertCsvError(dir, "row_id,symbol\nR1,SYN-ALFA\nR1,SYN-BRVO\n", "duplicate row_id R1");
        assertCsvError(dir, "row_id,symbol\nR1,SYN-ALFA,extra\n", "outside the header columns");
        assertCsvError(dir, "row_id,symbol\nR1,\"SYN-ALFA\n", "unterminated quoted field");
        assertCsvError(dir, "row_id,symbol,symbol\nR1,A,B\n", "duplicate column 'symbol'");
        assertCsvError(dir, "", "empty file");
    }

    private static void assertCsvError(Path dir, String content, String expected) throws Exception {
        Path f = Files.createTempFile(dir, "bad", ".csv");
        Files.write(f, content.getBytes(StandardCharsets.UTF_8));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> WatchlistCsvReader.read(f));
        assertTrue(e.getMessage().contains(expected), () -> "'" + e.getMessage() + "' should contain '" + expected + "'");
    }

    @Test
    void excelSkipsBlankRowsAndRejectsMissingSheetOrNumericDates(@TempDir Path dir) throws Exception {
        Path f = dir.resolve("w.xlsx");
        try (XSSFWorkbook wb = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(f)) {
            Sheet s = wb.createSheet("Suggested");
            Row h = s.createRow(0);
            h.createCell(0).setCellValue("row_id");
            h.createCell(1).setCellValue("Symbol");
            h.createCell(2).setCellValue("added_on");
            Row r1 = s.createRow(1);
            r1.createCell(0).setCellValue("R1");
            r1.createCell(1).setCellValue("SYN-ALFA");
            r1.createCell(2).setCellValue("2026-10-01");
            s.createRow(2).createCell(0).setCellValue("  ");
            Row r4 = s.createRow(4);
            r4.createCell(0).setCellValue("R2");
            r4.createCell(1).setCellValue("SYN-BRVO");
            r4.createCell(2).setCellValue(46000.0);
            wb.write(out);
        }
        IllegalArgumentException numericDate = assertThrows(IllegalArgumentException.class,
                () -> WatchlistExcelReader.read(f, "Suggested"));
        assertTrue(numericDate.getMessage().contains("added_on must be a date cell or ISO text"));
        IllegalArgumentException sheet = assertThrows(IllegalArgumentException.class, () -> WatchlistExcelReader.read(f, "Nope"));
        assertTrue(sheet.getMessage().contains("no sheet named 'Nope'"));
    }

    @Test
    void loaderPicksTheReaderByExtension() {
        assertEquals(6, CaseLoader.loadWatchlist(CSV, null).size());
        assertEquals(6, CaseLoader.loadWatchlist(XLSX, null).size());
        assertThrows(IllegalArgumentException.class, () -> CaseLoader.loadWatchlist(Paths.get("x.txt"), null));
    }
}
