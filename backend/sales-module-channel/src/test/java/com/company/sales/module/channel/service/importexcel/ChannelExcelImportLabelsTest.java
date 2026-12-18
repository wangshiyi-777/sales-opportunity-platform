package com.company.sales.module.channel.service.importexcel;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Excel 导入的纯逻辑规则（不连库）。
 */
class ChannelExcelImportLabelsTest {

    /**
     * 标签表必须容忍 null key：库里结算方式、阶段这些字段老数据常为空。
     * 以前用 Map.of(...) 建的不可变 Map 对 null key 调 get / getOrDefault 会直接抛
     * NullPointerException，导致整行导入失败（线上曾出现 6 行失败）。
     */
    @Test
    void labelMapsTolerateNullKeys() {
        for (var labelMap : List.of(
                ChannelExcelImportService.SETTLEMENT_LABEL,
                ChannelExcelImportService.STAGE_LABEL,
                ChannelExcelImportService.PROJECT_STATUS_LABEL)) {
            assertEquals("空", labelMap.getOrDefault(null, "空"));
            assertNull(labelMap.get(null));
        }
        assertEquals("云公司", ChannelExcelImportService.SETTLEMENT_LABEL.get("cloud"));
        assertEquals("赢单", ChannelExcelImportService.STAGE_LABEL.get("won"));
        assertEquals("交付中", ChannelExcelImportService.PROJECT_STATUS_LABEL.get("delivering"));
    }

    /**
     * R6-11：流式（POI SAX）解析的结果与原 DOM 解析口径一致：表头映射、数值原样、跳过约定的工作表。
     */
    @Test
    void streamingParseReadsHeaderColumnsAndAmounts() throws Exception {
        var service = new ChannelExcelImportService();
        var skipped = new ArrayList<String>();
        var rows = service.parse(workbook(
                new Object[]{"1", "渠道A", "定开", "客户甲", "项目一", "已签约", "是", 100, 60, 80, 120, "云公司", "进行中", "最新", "备注", "是", 120, "是", 120}
        ), skipped);
        assertEquals(1, rows.size(), () -> "应解析出 1 行，实际：" + rows.size());
        var row = rows.get(0);
        assertEquals("项目一", row.project);
        assertEquals("渠道A", row.channel);
        assertEquals("客户甲", row.customer);
        // 万元列：100 万 → 1,000,000
        assertEquals(0, new BigDecimal("1000000").compareTo(row.telecomAmount));
        // 元列：120 → 120.00
        assertEquals(0, new BigDecimal("120.00").compareTo(row.invoiced));
        assertEquals(0, new BigDecimal("120.00").compareTo(row.received));
        // 「培育中心」不在排除表里，但缺「项目名称」列会被跳过
        assertTrue(skipped.stream().anyMatch(s -> s.contains("没有「项目名称」列")),
                () -> "应跳过缺项目名称列的工作表，实际跳过：" + skipped);
    }

    /**
     * R2-15：成本价 / 约定价填 0 按未填处理（不当作有效成本价），并给出提示。
     */
    @Test
    void zeroWanAmountsTreatedAsUnfilled() throws Exception {
        var service = new ChannelExcelImportService();
        var rows = service.parse(workbook(
                new Object[]{"1", "渠道A", "定开", "客户甲", "零成本项目", "已签约", "是", 100, 0, 0, 120, "云公司", "进行中", "最新", "备注", "是", 120, "是", 120}
        ), new ArrayList<>());
        assertEquals(1, rows.size());
        var row = rows.get(0);
        assertNull(row.costPrice, "成本价填 0 应按未填处理，不能当成 0 元成本价");
        assertNull(row.agreedPrice, "约定价填 0 应按未填处理");
        assertTrue(row.warnings.stream().anyMatch(w -> w.contains("填的是 0")),
                () -> "0 元金额应给出「按未填处理」提示，实际：" + row.warnings);
    }

    private static java.io.InputStream workbook(Object[]... rows) throws Exception {
        try (var book = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            String[] header = {"序号", "归属", "开发模式", "客户名称", "项目名称", "电信商机状态", "公司签约", "电信签约金额（万元）",
                    "成本报价（万元）", "约定金额（万元）", "公司签约金额（万元）", "结算方式", "状态", "最新进展", "备注", "是否开票", "开票金额",
                    "是否收款", "收款金额"};
            var sheet = book.createSheet("低代码+定开");
            var head = sheet.createRow(0);
            for (int i = 0; i < header.length; i++) {
                head.createCell(i).setCellValue(header[i]);
            }
            for (int r = 0; r < rows.length; r++) {
                var row = sheet.createRow(r + 1);
                for (int i = 0; i < rows[r].length; i++) {
                    Object value = rows[r][i];
                    if (value instanceof Number number) {
                        row.createCell(i).setCellValue(number.doubleValue());
                    } else if (value != null) {
                        row.createCell(i).setCellValue(value.toString());
                    }
                }
            }
            var skipped = book.createSheet("说明页");
            skipped.createRow(0).createCell(0).setCellValue("归属");
            skipped.createRow(1).createCell(0).setCellValue("烟火识别");
            book.write(out);
            return new ByteArrayInputStream(out.toByteArray());
        }
    }

    /** P1-3：中间夹空行时，行的「Excel 行号」要按真实物理行号还原（不是列表下标）。 */
    @Test
    void emptyRowInMiddleKeepsRealExcelRowNumber() throws Exception {
        var service = new ChannelExcelImportService();
        String[] header = {"序号", "归属", "开发模式", "客户名称", "项目名称", "电信商机状态", "公司签约", "电信签约金额（万元）",
                "成本报价（万元）", "约定金额（万元）", "公司签约金额（万元）", "结算方式", "状态", "最新进展", "备注", "是否开票", "开票金额",
                "是否收款", "收款金额"};
        var buffer = new ByteArrayOutputStream();
        try (var book = new XSSFWorkbook()) {
            var sheet = book.createSheet("低代码+定开");
            var head = sheet.createRow(0);
            for (int i = 0; i < header.length; i++) {
                head.createCell(i).setCellValue(header[i]);
            }
            // 第 2 行有数据（Excel 行号 2）
            var r1 = sheet.createRow(1);
            r1.createCell(4).setCellValue("第一行项目");
            r1.createCell(1).setCellValue("渠道A");
            // 第 3 行整行留空（不创建）
            // 第 4 行有数据（Excel 行号 4）
            var r3 = sheet.createRow(3);
            r3.createCell(4).setCellValue("第四行项目");
            r3.createCell(1).setCellValue("渠道B");
            book.write(buffer);
        }
        var rows = service.parse(new ByteArrayInputStream(buffer.toByteArray()), new ArrayList<>());
        assertEquals(2, rows.size());
        assertEquals("第一行项目", rows.get(0).project);
        assertEquals(2, rows.get(0).rowNo, "第一行数据的 Excel 行号应为 2");
        assertEquals("第四行项目", rows.get(1).project);
        assertEquals(4, rows.get(1).rowNo, "跳过空行后，第二行数据的 Excel 行号应为 4（不是 3）");
    }

    /** P1-3：.xls（HSSF）走 DOM 兜底也能正常解析。 */
    @Test
    void xlsFileFallsBackToDomAndParses() throws Exception {
        var service = new ChannelExcelImportService();
        String[] header = {"序号", "归属", "开发模式", "客户名称", "项目名称", "电信商机状态", "公司签约", "电信签约金额（万元）",
                "成本报价（万元）", "约定金额（万元）", "公司签约金额（万元）", "结算方式", "状态", "最新进展", "备注", "是否开票", "开票金额",
                "是否收款", "收款金额"};
        var buffer = new ByteArrayOutputStream();
        try (var book = new org.apache.poi.hssf.usermodel.HSSFWorkbook()) {
            var sheet = book.createSheet("低代码+定开");
            var head = sheet.createRow(0);
            for (int i = 0; i < header.length; i++) {
                head.createCell(i).setCellValue(header[i]);
            }
            var row = sheet.createRow(1);
            row.createCell(1).setCellValue("渠道X");
            row.createCell(4).setCellValue("xls项目");
            row.createCell(10).setCellValue(120); // 公司签约金额（万元）
            book.write(buffer);
        }
        var rows = service.parse(new ByteArrayInputStream(buffer.toByteArray()), new ArrayList<>());
        assertEquals(1, rows.size(), () -> "xls 应能解析，实际：" + rows);
        assertEquals("xls项目", rows.get(0).project);
        assertEquals("渠道X", rows.get(0).channel);
        assertEquals(0, new BigDecimal("1200000").compareTo(rows.get(0).contractAmount));
    }

    /** P2 item1：公式错误值（#DIV/0!）不能被当文本读成 "ERROR:..."、金额列也不能被取成 0，且要给出提示。 */
    @Test
    void formulaErrorCellsAreNotReadAsTextOrZero() throws Exception {
        var service = new ChannelExcelImportService();
        String[] header = {"序号", "归属", "开发模式", "客户名称", "项目名称", "电信商机状态", "公司签约", "电信签约金额（万元）",
                "成本报价（万元）", "约定金额（万元）", "公司签约金额（万元）", "结算方式", "状态", "最新进展", "备注", "是否开票", "开票金额",
                "是否收款", "收款金额"};
        var buffer = new ByteArrayOutputStream();
        try (var book = new XSSFWorkbook()) {
            var sheet = book.createSheet("低代码+定开");
            var head = sheet.createRow(0);
            for (int i = 0; i < header.length; i++) {
                head.createCell(i).setCellValue(header[i]);
            }
            var row = sheet.createRow(1);
            row.createCell(4).setCellValue("公式错误项目");
            row.createCell(1).setCellValue("渠道E");
            // 成本报价（万元）列 = 1/0 → #DIV/0!；开票金额列 = 1/0 → #DIV/0!
            row.createCell(8).setCellFormula("1/0");
            row.createCell(16).setCellFormula("1/0");
            var evaluator = book.getCreationHelper().createFormulaEvaluator();
            evaluator.evaluateAll();
            book.write(buffer);
        }
        var rows = service.parse(new ByteArrayInputStream(buffer.toByteArray()), new ArrayList<>());
        assertEquals(1, rows.size());
        var row = rows.get(0);
        assertNull(row.costPrice, "公式错误值的成本价不应被当成有效金额（更不能取成 0）");
        assertNull(row.invoiced, "公式错误值的开票金额不应被当成有效金额");
        // 文本列不能出现 "ERROR:..." 字样
        assertTrue(row.project == null || !row.project.contains("ERROR:"), () -> "文本列不应读成 ERROR:，实际：" + row.project);
        assertTrue(row.warnings.stream().anyMatch(w -> w.contains("公式错误值")),
                () -> "含公式错误值的行应给出提示，实际：" + row.warnings);
    }
}
