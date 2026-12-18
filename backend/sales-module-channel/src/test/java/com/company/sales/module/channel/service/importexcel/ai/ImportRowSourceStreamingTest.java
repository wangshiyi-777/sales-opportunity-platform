package com.company.sales.module.channel.service.importexcel.ai;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R6-11（B1）：{@link ImportRowSource} 改走 {@link com.company.sales.module.channel.service.importexcel.StreamingSheetReader}
 * 后的读取口径回归（纯逻辑，不连库）。
 *
 * <p>锁三件事：排除表要跳过、缺「项目名称」列的表要跳过、真实物理行号要能还原成「Excel 第几行」
 * （SAX 只对有数据的行回调，用列表下标推行号会错位）。
 */
class ImportRowSourceStreamingTest {

    private static final String SHEET = "低代码+定开";

    @Test
    void readsSheetsWithProjectColumnAndKeepsPhysicalRowNumbers() throws Exception {
        var rows = new ImportRowSource().read(workbook());

        assertEquals(2, rows.size(), () -> "应读到 2 行有项目名称的数据，实际：" + rows.size());

        var first = rows.get(0);
        assertEquals(SHEET, first.getSheet());
        assertEquals(2, first.getRowNo(), "Excel 第 2 行（0 基 rowNum=1）");
        assertEquals("项目A", first.getCells().get("项目名称"));
        assertEquals("客户甲", first.getCells().get("客户名称"));
        assertEquals("12.5", first.getCells().get("约定金额（万元）"), "数值列与旧 text() 口径一致（原样数字串、去尾零）");

        var second = rows.get(1);
        assertEquals(4, second.getRowNo(), "第 3 行项目名称为空被跳过，行号必须仍按物理行还原");
        assertEquals("项目B", second.getCells().get("项目名称"));
        assertFalse(second.getCells().containsKey("约定金额（万元）"), "空单元格不进 cells");
    }

    @Test
    void skipsExcludedSheetAndSheetWithoutProjectColumn() throws Exception {
        var rows = new ImportRowSource().read(workbook());
        assertTrue(rows.stream().noneMatch(row -> row.getSheet().equals("培育中心")), "排除表不得读入");
        assertTrue(rows.stream().noneMatch(row -> row.getSheet().equals("没有项目名称")), "缺「项目名称」列的表应跳过");
    }

    /**
     * P1-2：{@code [Red]#,##0} 是数字格式而非日期，12.5 必须原样读出，不能被 DataFormatter 四舍五入成 13。
     * 自写的「含 y/m/d/h/s」正则会把带字母的红色数字格式误判为日期。
     */
    @Test
    void readsRedNumberFormatWithoutRounding() throws Exception {
        try (var book = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            var sheet = book.createSheet("金额精度");
            var style = book.createCellStyle();
            style.setDataFormat(book.createDataFormat().getFormat("[Red]#,##0"));
            var cell = sheet.createRow(0).createCell(0);
            cell.setCellValue(12.5);
            cell.setCellStyle(style);
            book.write(out);

            var rows = readRows(out.toByteArray(), "金额精度");
            assertEquals("12.5", rows.get(0).cells().get(0),
                    "[Red]#,##0 是数字格式，12.5 不能被格式化成 13");
        }
    }

    /** P1-2：公式单元格读出缓存计算值，不读公式文本本身。 */
    @Test
    void readsFormulaCachedValue() throws Exception {
        try (var book = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            var sheet = book.createSheet("公式");
            var cell = sheet.createRow(0).createCell(0);
            cell.setCellFormula("6*7");
            book.getCreationHelper().createFormulaEvaluator().evaluateFormulaCell(cell);
            book.write(out);

            var rows = readRows(out.toByteArray(), "公式");
            assertEquals("42", rows.get(0).cells().get(0), "公式单元格应读出缓存计算值 42");
        }
    }

    /**
     * P1-2：第 0 行是空 {@code <row>} 时该表整表跳过——锁定「第一行永远是表头」的语义，
     * 不能把空行忽略后拿第一条数据当表头。
     */
    @Test
    void emptyHeaderRowSkipsWholeSheet() throws Exception {
        try (var book = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            var sheet = book.createSheet("空首行");
            sheet.createRow(0);
            var header = sheet.createRow(1);
            header.createCell(0).setCellValue("项目名称");
            header.createCell(1).setCellValue("客户名称");
            var data = sheet.createRow(2);
            data.createCell(0).setCellValue("项目A");
            book.write(out);

            var result = new ImportRowSource().read(new ByteArrayInputStream(out.toByteArray()));
            assertTrue(result.isEmpty(), "第 0 行是空 <row> 时整表跳过（空行仍是表头，不能拿数据行当表头）");
        }
    }

    /** P1-2：1E10 这类大整数必须读出纯数字串，不能变成科学计数法。 */
    @Test
    void readsLargeIntegerWithoutScientificNotation() throws Exception {
        try (var book = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            var sheet = book.createSheet("大额");
            sheet.createRow(0).createCell(0).setCellValue(1.0E10);
            book.write(out);

            var rows = readRows(out.toByteArray(), "大额");
            assertEquals("10000000000", rows.get(0).cells().get(0), "1E10 应读出纯数字串");
        }
    }

    /** 直接用读取器取某张表的行（这 4 条用例只验数值格式口径，不依赖「项目名称」表头语义）。 */
    private static java.util.List<com.company.sales.module.channel.service.importexcel.StreamingSheetReader.RowData>
            readRows(byte[] bytes, String sheetName) throws Exception {
        var found = new java.util.ArrayList<com.company.sales.module.channel.service.importexcel.StreamingSheetReader.RowData>();
        com.company.sales.module.channel.service.importexcel.StreamingSheetReader.forEachSheet(
                new ByteArrayInputStream(bytes), sheet -> {
                    if (sheetName.equals(sheet.name())) {
                        found.addAll(sheet.rows());
                    }
                });
        return found;
    }

    private static ByteArrayInputStream workbook() throws Exception {
        try (var book = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            var sheet = book.createSheet(SHEET);
            var head = sheet.createRow(0);
            head.createCell(0).setCellValue("项目名称");
            head.createCell(1).setCellValue("客户名称");
            head.createCell(2).setCellValue("约定金额（万元）");
            var row1 = sheet.createRow(1);
            row1.createCell(0).setCellValue("项目A");
            row1.createCell(1).setCellValue("客户甲");
            row1.createCell(2).setCellValue(12.5);
            // 第 3 行项目名称留空：必须跳过，但第 4 行的行号不能被压成 3
            sheet.createRow(2).createCell(1).setCellValue("只有客户");
            var row3 = sheet.createRow(3);
            row3.createCell(0).setCellValue("项目B");

            var excluded = book.createSheet("培育中心");
            excluded.createRow(0).createCell(0).setCellValue("项目名称");
            excluded.createRow(1).createCell(0).setCellValue("不该被读到");

            var noProjectColumn = book.createSheet("没有项目名称");
            noProjectColumn.createRow(0).createCell(0).setCellValue("客户名称");
            noProjectColumn.createRow(1).createCell(0).setCellValue("客户丁");

            book.write(out);
            return new ByteArrayInputStream(out.toByteArray());
        }
    }
}
