package com.company.sales.module.channel.service.importexcel.ai;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.service.importexcel.ChannelExcelImportService;
import com.company.sales.module.channel.service.importexcel.StreamingSheetReader;
import lombok.Data;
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
 *
 * <p>R6-11（B1）：改用 {@link StreamingSheetReader} 的 SAX 逐表读取，不再
 * {@code WorkbookFactory.create} 把整份工作簿展开成全内存 DOM —— 16MB 高密 xlsx 展开后可达 GB 级，
 * 草稿预览会直接把服务打挂。日期文本 / 纯数字 / 公式缓存值的口径与规则导入路径完全一致（同一读取器）。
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
        StreamingSheetReader.forEachSheet(input, sheetData -> {
            String name = sheetData.name().trim();
            if (ChannelExcelImportService.EXCLUDED_SHEETS.contains(name)) {
                return;
            }
            // 与规则导入路径同口径：第一行（含空 <row>）当表头，对齐 Workbook#getFirstRowNum 的语义。
            if (sheetData.rows().isEmpty()) {
                return;
            }
            StreamingSheetReader.RowData headerRow = sheetData.rows().get(0);
            Map<String, Integer> columns = ChannelExcelImportService.headerIndex(headerRow.cells());
            Integer projectColumn = ChannelExcelImportService.column(columns, "项目名称");
            if (projectColumn == null) {
                return;
            }
            Map<Integer, String> titles = headerRow.cells();
            for (int index = 1; index < sheetData.rows().size(); index++) {
                StreamingSheetReader.RowData rowData = sheetData.rows().get(index);
                Map<Integer, String> row = rowData.cells();
                if (StrUtil.isBlank(ChannelExcelImportService.pick(row, projectColumn))) {
                    continue;
                }
                RawRow raw = new RawRow();
                raw.setSheet(name);
                // rowNum 是 0 基物理行号，对外仍是「Excel 第几行」（1 基）
                raw.setRowNo(rowData.rowNum() + 1);
                for (Map.Entry<Integer, String> title : titles.entrySet()) {
                    String label = StrUtil.trimToNull(title.getValue());
                    if (StrUtil.isBlank(label)) {
                        continue;
                    }
                    String value = StrUtil.trimToNull(row.get(title.getKey()));
                    if (value != null && !value.isBlank()) {
                        raw.getCells().put(label, value);
                    }
                }
                if (!raw.getCells().isEmpty()) {
                    result.add(raw);
                }
            }
        });
        return result;
    }

}
