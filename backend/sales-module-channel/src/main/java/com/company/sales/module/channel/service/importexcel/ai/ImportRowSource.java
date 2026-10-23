package com.company.sales.module.channel.service.importexcel.ai;

import lombok.Data;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 读表：每个工作表、每行原样读出「列名 → 单元格文本」，不做任何解释。
 */
@Component
public class ImportRowSource {

    @Data
    public static class RawRow {
        private String sheet;
        private int rowNo;
        private Map<String, String> cells = new LinkedHashMap<>();
    }

    public List<RawRow> read(InputStream input) throws Exception {
        List<RawRow> result = new ArrayList<>();
        DataFormatter formatter = new DataFormatter();
        try (Workbook book = WorkbookFactory.create(input)) {
            for (int index = 0; index < book.getNumberOfSheets(); index++) {
                Sheet sheet = book.getSheetAt(index);
                Row header = sheet.getRow(sheet.getFirstRowNum());
                if (header == null) {
                    continue;
                }
                List<String> columns = new ArrayList<>();
                for (int cell = 0; cell < header.getLastCellNum(); cell++) {
                    columns.add(text(formatter, header.getCell(cell)));
                }
                for (int rowIndex = sheet.getFirstRowNum() + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                    Row row = sheet.getRow(rowIndex);
                    if (row == null) {
                        continue;
                    }
                    RawRow raw = new RawRow();
                    raw.setSheet(sheet.getSheetName());
                    raw.setRowNo(rowIndex + 1);
                    boolean hasValue = false;
                    for (int cell = 0; cell < columns.size(); cell++) {
                        String name = columns.get(cell);
                        if (name == null || name.isBlank()) {
                            continue;
                        }
                        String value = text(formatter, row.getCell(cell));
                        if (value != null && !value.isBlank()) {
                            raw.getCells().put(name, value);
                            hasValue = true;
                        }
                    }
                    if (hasValue) {
                        result.add(raw);
                    }
                }
            }
        }
        return result;
    }

    private static String text(DataFormatter formatter, Cell cell) {
        if (cell == null || cell.getCellType() == CellType.BLANK) {
            return null;
        }
        return formatter.formatCellValue(cell).trim();
    }

}
