package com.utilities;


import org.apache.poi.ss.usermodel.*;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Utility class for reading Excel files. It simplifies reading data from Excel sheets into Java structures.
 */
public class ExcelUtil {

    private Sheet workSheet;
    private Workbook workBook;
    private String path;
    /** Locale-independent text formatting (cell.toString() gave "1.0" for 1 and locale-specific dates). */
    private final DataFormatter formatter = new DataFormatter(Locale.US);

    /**
     * Initializes an ExcelUtil instance which loads the workbook and worksheet from the given path and sheet name.
     *
     * @param path The file path of the Excel workbook.
     * @param sheetName The name of the sheet within the workbook to be used.
     */
    public ExcelUtil(String path, String sheetName) {
        this.path = path;
        try (FileInputStream excelFile = new FileInputStream(path)) {
            workBook = WorkbookFactory.create(excelFile);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read workbook " + path, e);
        }
        workSheet = workBook.getSheet(sheetName);
        if (workSheet == null) {
            throw new IllegalArgumentException("No sheet '" + sheetName + "' in " + path);
        }
    }

    /**
     * Retrieves the data rows of the worksheet as a list of maps.
     * Each map represents a row where the key is the column name and the value is the cell content.
     * The header row is not returned as data (the baseline returned it as the first "data" row, which callers
     * had to filter out), and empty rows are skipped instead of throwing a NullPointerException.
     *
     * @return List of maps, each representing a data row with column names as keys and cell contents as values.
     */
    public List<Map<String, String>> getDataList() {
        List<String> columns = getColumnsNames();
        List<Map<String, String>> data = new ArrayList<>();

        for (int i = 1; i < rowCount(); i++) {
            Row row = workSheet.getRow(i);
            if (row == null) {
                continue;
            }
            Map<String, String> rowMap = new HashMap<>();
            boolean blank = true;
            for (Cell cell : row) {
                int columnIndex = cell.getColumnIndex();
                if (columnIndex >= columns.size()) {
                    continue;
                }
                String value = formatter.formatCellValue(cell).strip();
                blank &= value.isEmpty();
                rowMap.put(columns.get(columnIndex), value);
            }
            if (!blank) {
                data.add(rowMap);
            }
        }
        return data;
    }

    /**
     * Retrieves the column names from the first row of the worksheet.
     *
     * @return A list of strings representing the column names.
     */
    public List<String> getColumnsNames() {
        List<String> columns = new ArrayList<>();

        for (Cell cell : workSheet.getRow(0)) {
            columns.add(formatter.formatCellValue(cell).strip());
        }
        return columns;
    }

    public int rowCount() {
        return workSheet.getLastRowNum() + 1;
    }

}
