package com.company.sales.module.channel.service.importexcel.ai;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.service.importexcel.ChannelExcelImportService;
import lombok.Data;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 读表：每个工作表、每行原样读出「列名 → 单元格文本」，不做任何解释。
 *
 * <p>工作表过滤与单元格取值口径完全复用 {@link ChannelExcelImportService}（同一套
 * 排除表、「项目名称」列判断、公式取计算值），避免 AI 路径读到规则路径不会导入的表或公式本身。
 */
@Component
public class ImportRowSource {

    @Data
    public static class RawRow {
        private String sheet;
        private int rowNo;
        private Map<String, String> cells = new java.util.LinkedHashMap<>();
    }

    public List<RawRow> read(InputStream input) throws Exception {
        List<RawRow> result = new ArrayList<>();
        DataFormatter formatter = new DataFormatter();
        try (Workbook book = WorkbookFactory.create(input)) {
            for (Sheet sheet : book) {
                String name = sheet.getSheetName().trim();
                if (ChannelExcelImportService.EXCLUDED_SHEETS.contains(name)) {
                    continue;
                }
                Row header = sheet.getRow(sheet.getFirstRowNum());
                Map<String, Integer> columns = header == null ? Map.of()
                        : ChannelExcelImportService.headerIndex(header, formatter);
                Integer projectColumn = ChannelExcelImportService.column(columns, "项目名称");
                if (projectColumn == null) {
                    continue;
                }
                List<String> titles = new ArrayList<>();
                for (int cell = 0; cell < header.getLastCellNum(); cell++) {
                    titles.add(ChannelExcelImportService.text(header, cell, formatter));
                }
                for (int rowIndex = sheet.getFirstRowNum() + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                    Row row = sheet.getRow(rowIndex);
                    if (row == null || StrUtil.isBlank(ChannelExcelImportService.text(row, projectColumn, formatter))) {
                        continue;
                    }
                    RawRow raw = new RawRow();
                    raw.setSheet(name);
                    raw.setRowNo(rowIndex + 1);
                    for (int cell = 0; cell < titles.size(); cell++) {
                        String title = titles.get(cell);
                        if (StrUtil.isBlank(title)) {
                            continue;
                        }
                        String value = ChannelExcelImportService.text(row, cell, formatter);
                        if (value != null && !value.isBlank()) {
                            raw.getCells().put(title, value);
                        }
                    }
                    if (!raw.getCells().isEmpty()) {
                        result.add(raw);
                    }
                }
            }
        }
        return result;
    }

}
