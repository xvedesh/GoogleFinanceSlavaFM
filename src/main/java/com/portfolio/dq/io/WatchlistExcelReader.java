package com.portfolio.dq.io;

import com.portfolio.dq.model.SourceRef;
import com.portfolio.dq.model.WatchlistRow;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads a watchlist sheet with the same columns and rules as {@link WatchlistCsvReader}. Date cells are converted
 * from the Excel serial number (1900 date system) to an ISO date, so the result does not depend on the cell's
 * display format, the JVM default locale or the JVM time zone.
 */
public final class WatchlistExcelReader {

    private static final LocalDate EXCEL_EPOCH_1900 = LocalDate.of(1899, 12, 30);

    private WatchlistExcelReader() {
    }

    public static List<WatchlistRow> read(Path file, String sheetName) {
        String name = file.getFileName().toString();
        try (InputStream in = Files.newInputStream(file); Workbook wb = WorkbookFactory.create(in)) {
            Sheet sheet = wb.getSheet(sheetName);
            if (sheet == null) {
                throw new IllegalArgumentException(name + ": no sheet named '" + sheetName + "'");
            }
            DataFormatter text = new DataFormatter(Locale.ROOT);
            Row headerRow = sheet.getRow(0);
            if (headerRow == null) {
                throw new IllegalArgumentException(name + ": header row expected in sheet " + sheetName);
            }
            List<String> header = new ArrayList<>();
            for (int c = 0; c < headerRow.getLastCellNum(); c++) {
                Cell cell = headerRow.getCell(c);
                header.add(cell == null ? "" : text.formatCellValue(cell));
            }
            HeaderIndex idx = HeaderIndex.of(header, name);
            Map<Integer, String> nameByColumn = new LinkedHashMap<>();
            for (int c = 0; c < header.size(); c++) {
                nameByColumn.put(c, header.get(c).strip().toLowerCase(Locale.ROOT));
            }
            List<WatchlistRow> rows = new ArrayList<>();
            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                List<String> cells = new ArrayList<>();
                boolean blank = true;
                int width = Math.max(header.size(), row.getLastCellNum());
                for (int c = 0; c < width; c++) {
                    String v = cellText(row.getCell(c), "added_on".equals(nameByColumn.get(c)), text);
                    blank &= v.isBlank();
                    cells.add(v);
                }
                if (blank) {
                    continue;
                }
                String where = name + " sheet " + sheetName + " row " + (r + 1);
                rows.add(WatchlistFields.toRow(idx.values(cells, where),
                        new SourceRef(name, "sheet " + sheetName + " row " + (r + 1)), where));
            }
            WatchlistFields.requireUniqueRowIds(rows, name);
            return rows;
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read workbook " + file, e);
        }
    }

    private static String cellText(Cell cell, boolean dateColumn, DataFormatter text) {
        if (cell == null) {
            return "";
        }
        if (dateColumn && cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            double serial = cell.getNumericCellValue();
            if (serial < 61) {
                throw new IllegalArgumentException("Excel dates before 1900-03-01 are not supported (serial " + serial + ")");
            }
            return EXCEL_EPOCH_1900.plusDays((long) Math.floor(serial)).toString();
        }
        if (cell.getCellType() == CellType.NUMERIC && !DateUtil.isCellDateFormatted(cell) && dateColumn) {
            throw new IllegalArgumentException("added_on must be a date cell or ISO text, got number " + cell.getNumericCellValue());
        }
        return text.formatCellValue(cell).strip();
    }
}
