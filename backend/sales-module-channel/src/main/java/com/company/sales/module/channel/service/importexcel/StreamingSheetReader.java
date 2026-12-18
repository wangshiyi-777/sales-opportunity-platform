package com.company.sales.module.channel.service.importexcel;

import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.util.XMLHelper;
import org.apache.poi.xssf.eventusermodel.ReadOnlySharedStringsTable;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler;
import org.apache.poi.xssf.model.SharedStrings;
import org.apache.poi.xssf.usermodel.XSSFComment;
import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;

import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * R6-11：Excel 流式读取（POI XSSF SAX 事件模型），避免 {@code WorkbookFactory.create} 把整份工作簿
 * 展开成全内存 DOM —— 16MB 的高密 xlsx 一旦展开可到 GB 级，直接把服务打挂（OOM）。
 *
 * <p>按「一个工作表一次」流式解析：每读完一个 sheet 就交给调用方消费，内存里最多只留一个 sheet
 * 的行数据（每行只保留下标 → 文本串）。数值列与旧 {@code text()} 口径一致（原样数字串、去尾零），
 * 公式取缓存结果、错误值转 null。行数据带<b>真实物理行号</b>（rowNum，从 0 开始），供上层还原
 * 「Excel 第几行」——SAX 只对含数据的行回调，跳过的空行不能用列表下标推断行号。
 *
 * <p>.xls（HSSF）不是 OOXML，走 DOM 兜底（.xls 体积小、行数有限，不会 OOM），输出同一种 {@link SheetData}。
 */
public final class StreamingSheetReader {

    private StreamingSheetReader() {
    }

    /** 一行：真实物理行号（0 基）+ 列下标 → 文本。 */
    public record RowData(int rowNum, Map<Integer, String> cells, boolean errorCell) {
    }

    /** 一个工作表：名字 + 逐行数据。List 下标不代表 Excel 行号，行号看 {@link RowData#rowNum()}。 */
    public record SheetData(String name, List<RowData> rows) {
    }

    /** 逐工作表回调。 */
    @FunctionalInterface
    public interface SheetConsumer {
        void accept(SheetData sheet);
    }

    /** 流式解析整本工作簿，逐个 sheet 回调。xlsx 走 SAX；xls 走 DOM 兜底。 */
    public static void forEachSheet(InputStream input, SheetConsumer consumer) throws Exception {
        byte[] bytes = input.readAllBytes();
        if (!isOoxml(bytes)) {
            parseXlsFallback(bytes, consumer);
            return;
        }
        // 落临时文件：OPCPackage 需要可随机回退的底层，InputStream 不行；用完即删，不占长期空间。
        Path temp = Files.createTempFile("channel-xlsx-", ".xlsx");
        try {
            Files.write(temp, bytes);
            // 只读打开：导入只读取，不需要写权限；READ 模式也更省内存、不会误改源文件
            try (OPCPackage pkg = OPCPackage.open(temp.toFile(), PackageAccess.READ)) {
                XSSFReader reader = new XSSFReader(pkg);
                // false：保持准确读取（否则连续空格/富文本可能被压缩），与旧 DataFormatter 结果更贴近
                SharedStrings strings = new ReadOnlySharedStringsTable(pkg, false);
                var styles = reader.getStylesTable();
                DataFormatter formatter = new RawNumberFormatter();
                XSSFReader.SheetIterator sheetIterator = reader.getSheetIterator();
                while (sheetIterator.hasNext()) {
                    try (InputStream sheetStream = sheetIterator.next()) {
                        // getSheetName() 反映的是「刚 next 出来的那张表」，必须在 next() 之后取
                        String name = sheetIterator.getSheetName();
                        List<RowData> rows = new ArrayList<>();
                        Map<Integer, String>[] current = new Map[]{new LinkedHashMap<>()};
                        boolean[] errorCell = new boolean[]{false};
                        XSSFSheetXMLHandler handler = new XSSFSheetXMLHandler(styles, strings,
                                new XSSFSheetXMLHandler.SheetContentsHandler() {
                                    @Override
                                    public void startRow(int rowNum) {
                                        current[0] = new LinkedHashMap<>();
                                        errorCell[0] = false;
                                    }

                                    @Override
                                    public void endRow(int rowNum) {
                                        rows.add(new RowData(rowNum, new LinkedHashMap<>(current[0]), errorCell[0]));
                                    }

                                    @Override
                                    public void cell(String cellReference, String formattedValue, XSSFComment comment) {
                                        if (cellReference == null) {
                                            return;
                                        }
                                        int column = columnIndex(cellReference);
                                        if (formattedValue == null) {
                                            return;
                                        }
                                        // 公式错误值：POI 的 SAX 回调把错误单元格格式化成 "ERROR:#N/A" / "ERROR:#DIV/0!" 等，
                                        // 不当作有效文本（否则文本列会读成 "ERROR:..."、金额列被 number() 取成 0），
                                        // 整列跳过并按错误行标记。兼容个别版本直接给 "#N/A" 的形式。
                                        if (formattedValue.startsWith("ERROR:")
                                                || "ERROR".equals(formattedValue)
                                                || (formattedValue.startsWith("#") && formattedValue.endsWith("!"))
                                                || "#N/A".equals(formattedValue)) {
                                            errorCell[0] = true;
                                            return;
                                        }
                                        if (!formattedValue.isEmpty()) {
                                            current[0].put(column, formattedValue);
                                        }
                                    }
                                }, formatter, false);
                        XMLReader parser = XMLHelper.newXMLReader();
                        parser.setContentHandler(handler);
                        parser.parse(new InputSource(sheetStream));
                        consumer.accept(new SheetData(name == null ? "" : name, rows));
                    }
                }
            }
        } finally {
            try {
                Files.deleteIfExists(temp);
            } catch (java.io.IOException ignore) {
                // 删除失败不影响结果
            }
        }
    }

    /** OOXML（xlsx）的 zip 头 'PK\x03\x04'；HSSF（xls）是 OLE2 'D0 CF 11 E0'。 */
    private static boolean isOoxml(byte[] bytes) {
        return bytes.length >= 4 && bytes[0] == 'P' && bytes[1] == 'K' && bytes[2] == 3 && bytes[3] == 4;
    }

    /** .xls 兜底：DOM 解析（.xls 行数有限、体积小，不会像高密 xlsx 那样爆内存）。 */
    private static void parseXlsFallback(byte[] bytes, SheetConsumer consumer) throws Exception {
        try (Workbook workbook = WorkbookFactory.create(new java.io.ByteArrayInputStream(bytes))) {
            DataFormatter formatter = new RawNumberFormatter();
            for (Sheet sheet : workbook) {
                List<RowData> rows = new ArrayList<>();
                int last = sheet.getLastRowNum();
                for (int index = sheet.getFirstRowNum(); index <= last; index++) {
                    Row row = sheet.getRow(index);
                    Map<Integer, String> cells = new LinkedHashMap<>();
                    boolean errorCell = false;
                    if (row != null) {
                        for (Cell cell : row) {
                            if (cell == null || cell.getCellType() == CellType.BLANK) {
                                continue;
                            }
                            String value = xlsCellText(cell, formatter);
                            if (value != null) {
                                cells.put(cell.getColumnIndex(), value);
                            } else if (cell.getCellType() == CellType.ERROR) {
                                errorCell = true;
                            }
                        }
                    }
                    // 与 SAX 对齐：只对「有内容或错误」的行产出（空行不产出），但保持真实 rowNum
                    if (!cells.isEmpty() || errorCell) {
                        rows.add(new RowData(index, cells, errorCell));
                    }
                }
                consumer.accept(new SheetData(sheet.getSheetName(), rows));
            }
        }
    }

    private static String xlsCellText(Cell cell, DataFormatter formatter) {
        if (cell.getCellType() == CellType.ERROR) {
            return null;
        }
        if (cell.getCellType() == CellType.FORMULA) {
            return switch (cell.getCachedFormulaResultType()) {
                case NUMERIC -> BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
                case STRING -> trimToNull(cell.getStringCellValue());
                case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
                default -> null;
            };
        }
        if (cell.getCellType() == CellType.NUMERIC) {
            return BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
        }
        if (cell.getCellType() == CellType.BOOLEAN) {
            return String.valueOf(cell.getBooleanCellValue());
        }
        return trimToNull(formatter.formatCellValue(cell));
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** "AB12" → 27（A=0, B=1, ... Z=25, AA=26）。 */
    public static int columnIndex(String ref) {
        int col = 0;
        for (int i = 0; i < ref.length(); i++) {
            char c = ref.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                col = col * 26 + (c - 'A' + 1);
            } else if (c >= 'a' && c <= 'z') {
                col = col * 26 + (c - 'a' + 1);
            } else {
                break;
            }
        }
        return col - 1;
    }

    /**
     * 数字原样输出（与 text() 的 Numeric 分支一致），日期按 cell 格式串化保留可读性。
     *
     * <p>日期判定交给 POI 的 {@link org.apache.poi.ss.usermodel.DateUtil#isADateFormat(int, String)}：
     * 自写的「包含 y/m/d/h/s」正则会把 {@code [Red]#,##0}、{@code #" days"} 这类带字母的<br>
     * 数字格式误判为日期，交给 {@code DataFormatter} 后 {@code 12.5} 会被按整数格式化成 {@code "13"}，
     * 破坏规则导入与 AI 草稿两条路径的金额精度。
     */
    private static final class RawNumberFormatter extends DataFormatter {
        @Override
        public String formatRawCellContents(double value, int formatIndex, String formatString, boolean use1904Windowing) {
            if (org.apache.poi.ss.usermodel.DateUtil.isADateFormat(formatIndex, formatString)) {
                return super.formatRawCellContents(value, formatIndex, formatString, use1904Windowing);
            }
            return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
        }
    }
}
