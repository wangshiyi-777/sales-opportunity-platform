package com.company.sales.module.channel.service.backup;

import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * 全量 Excel 备份：系统做主账本之后，定期把数据导成一份「打开就看得懂」的 Excel。
 *
 * <p>这是数据库每天备份之外的第二道保险：就算系统打不开，手上也有一份能看的账。
 * 每周日凌晨由 {@code channelExcelBackupJob} 自动导一份，也可以在「设置与其他 → 导入与备份」
 * 里手动导、下载。服务器只保留最近 {@link #KEEP} 份。
 *
 * <p>文件落在 {@code channel.excel-backup.dir}（容器里挂到宿主机，重启不丢）。
 */
@Slf4j
@Service
public class ChannelExcelBackupService {

    /** 服务器保留最近几份 */
    private static final int KEEP = 8;
    private static final String PREFIX = "渠道全量备份-";
    private static final String SUFFIX = ".xlsx";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    @Value("${channel.excel-backup.dir:${user.home}/channel-backup}")
    private String backupDir;

    @Resource
    private JdbcTemplate jdbcTemplate;

    /** 导出一份全量 Excel，返回文件名 */
    public String export() {
        Path dir = ensureDir();
        String fileName = PREFIX + LocalDateTime.now().format(STAMP) + SUFFIX;
        Path target = dir.resolve(fileName);
        try (Workbook workbook = new XSSFWorkbook()) {
            CellStyle header = headerStyle(workbook);
            writeSheet(workbook, header, "项目", PROJECT_SQL, PROJECT_HEADERS, "o");
            writeSheet(workbook, header, "合同", CONTRACT_SQL, CONTRACT_HEADERS, "ct");
            writeSheet(workbook, header, "应收计划", RECEIVABLE_SQL, RECEIVABLE_HEADERS, "rp");
            writeSheet(workbook, header, "到账", RECEIPT_SQL, RECEIPT_HEADERS, "r");
            writeSheet(workbook, header, "开票", INVOICE_SQL, INVOICE_HEADERS, "i");
            writeSheet(workbook, header, "渠道欠款", DEBT_SQL, DEBT_HEADERS, "o");
            writeSheet(workbook, header, "还款与核销", REPAY_SQL, REPAY_HEADERS, "r");
            try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                workbook.write(out);
                Files.write(target, out.toByteArray());
            }
        } catch (IOException error) {
            throw new IllegalStateException("导出全量 Excel 失败：" + error.getMessage(), error);
        }
        prune();
        log.info("[export][渠道全量 Excel 备份已导出：{}]", target);
        return fileName;
    }

    /** 备份文件列表（新的在前） */
    public List<Map<String, Object>> list() {
        Path dir = ensureDir();
        List<Map<String, Object>> files = new ArrayList<>();
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(SUFFIX))
                    .sorted(Comparator.comparing((Path path) -> path.getFileName().toString()).reversed())
                    .forEach(path -> {
                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("name", path.getFileName().toString());
                        try {
                            item.put("size", Files.size(path));
                            item.put("time", Files.getLastModifiedTime(path).toMillis());
                        } catch (IOException error) {
                            item.put("size", 0);
                            item.put("time", null);
                        }
                        files.add(item);
                    });
        } catch (IOException error) {
            log.warn("[list][读取备份目录失败：{}]", error.getMessage());
        }
        return files;
    }

    /** 读某份备份的内容（下载用）；文件名不合法或不存在返回 null */
    public byte[] load(String name) {
        if (name == null || !name.startsWith(PREFIX) || !name.endsWith(SUFFIX)
                || name.contains("/") || name.contains("\\") || name.contains("..")) {
            return null;
        }
        Path path = ensureDir().resolve(name);
        if (!Files.isRegularFile(path)) {
            return null;
        }
        try {
            return Files.readAllBytes(path);
        } catch (IOException error) {
            log.warn("[load][读取备份失败：{}]", error.getMessage());
            return null;
        }
    }

    private Path ensureDir() {
        Path dir = Paths.get(backupDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(dir);
        } catch (IOException error) {
            throw new IllegalStateException("无法创建备份目录 " + dir + "：" + error.getMessage(), error);
        }
        return dir;
    }

    /** 只保留最近 KEEP 份 */
    private void prune() {
        Path dir = ensureDir();
        try (Stream<Path> stream = Files.list(dir)) {
            List<Path> files = stream
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(SUFFIX))
                    .sorted(Comparator.comparing((Path path) -> path.getFileName().toString()).reversed())
                    .toList();
            for (int index = KEEP; index < files.size(); index++) {
                Files.deleteIfExists(files.get(index));
            }
        } catch (IOException error) {
            log.warn("[prune][清理旧备份失败：{}]", error.getMessage());
        }
    }

    private CellStyle headerStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        return style;
    }

    private Long tenant() {
        return com.company.sales.module.channel.framework.tenant.ChannelTenantContext.tenantId();
    }

    private void writeSheet(Workbook workbook, CellStyle header, String title, String sql, String[] headers) {
        writeSheet(workbook, header, title, sql, headers, "o");
    }

    private void writeSheet(Workbook workbook, CellStyle header, String title, String sql, String[] headers,
                            String alias) {
        Sheet sheet = workbook.createSheet(title);
        Row head = sheet.createRow(0);
        for (int index = 0; index < headers.length; index++) {
            Cell cell = head.createCell(index);
            cell.setCellValue(headers[index]);
            cell.setCellStyle(header);
            sheet.setColumnWidth(index, Math.min(42, Math.max(12, headers[index].length() * 3)) * 256);
        }
        // 四期（P-18）：备份原来不带租户条件，多租户时会把所有租户的数据导进同一个文件。
        // 这里由 SQL 里的 {TENANT} 占位符统一替换为当前租户条件（常量里用 :TENANT）。
        String scoped = sql.replace("{TENANT}", " AND " + alias + ".tenant_id=" + tenant());
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(scoped);
        int rowIndex = 1;
        for (Map<String, Object> data : rows) {
            Row row = sheet.createRow(rowIndex++);
            int column = 0;
            for (String label : headers) {
                row.createCell(column++).setCellValue(text(data.get(label)));
            }
        }
    }

    /** 数字原样、日期转文本、空值留空（Excel 里看得懂比类型精确更重要） */
    private static String text(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.stripTrailingZeros().toPlainString();
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate().toString();
        }
        return String.valueOf(value);
    }

    private static final String[] PROJECT_HEADERS = {
            "项目编码", "项目名称", "渠道", "客户", "阶段", "成本价", "约定价",
            "客户预算", "留存利润", "币种"
    };
    private static final String PROJECT_SQL = """
            SELECT o.code AS 项目编码, o.name AS 项目名称, p.name AS 渠道, c.name AS 客户,
                   IFNULL(dd.label, o.stage) AS 阶段, o.cost_price AS 成本价, o.agreed_price AS 约定价,
                   o.customer_budget AS 客户预算, o.retained_profit AS 留存利润, o.currency AS 币种
            FROM channel_opportunity o
            LEFT JOIN channel_party p ON p.id = o.primary_channel_party_id
            LEFT JOIN channel_party c ON c.id = o.collection_party_id
            LEFT JOIN system_dict_data dd ON dd.dict_type = 'channel_opportunity_stage'
                 AND dd.value = o.stage AND dd.deleted = b'0'
            WHERE o.deleted = b'0' {TENANT} ORDER BY o.id
            """;

    private static final String[] CONTRACT_HEADERS = {
            "合同编码", "合同名称", "类型", "所属项目", "合同额", "状态",
            "签署日", "生效日", "到期日", "币种"
    };
    private static final String CONTRACT_SQL = """
            SELECT ct.code AS 合同编码, ct.name AS 合同名称,
                   CASE ct.kind WHEN 'own' THEN '本方合同' ELSE '客户/渠道合同' END AS 类型,
                   o.name AS 所属项目, ct.amount AS 合同额, IFNULL(dd.label, ct.status) AS 状态,
                   ct.signed_date AS 签署日, ct.effective_date AS 生效日, ct.end_date AS 到期日, ct.currency AS 币种
            FROM channel_contract ct
            LEFT JOIN channel_opportunity o ON o.id = ct.opportunity_id
            LEFT JOIN system_dict_data dd ON dd.dict_type = 'channel_contract_status'
                 AND dd.value = ct.status AND dd.deleted = b'0'
            WHERE ct.deleted = b'0' {TENANT} ORDER BY ct.id
            """;

    private static final String[] RECEIVABLE_HEADERS = {
            "合同编码", "期次", "应收名称", "本期应收", "到期日", "触发依据", "状态"
    };
    private static final String RECEIVABLE_SQL = """
            SELECT ct.code AS 合同编码, rp.installment_no AS 期次, rp.name AS 应收名称,
                   rp.amount AS 本期应收, rp.due_date AS 到期日, rp.trigger_type AS 触发依据,
                   IFNULL(dd.label, rp.status) AS 状态
            FROM channel_receivable_plan rp
            LEFT JOIN channel_contract ct ON ct.id = rp.contract_id
            LEFT JOIN system_dict_data dd ON dd.dict_type = 'channel_receivable_plan_status'
                 AND dd.value = rp.status AND dd.deleted = b'0'
            WHERE rp.deleted = b'0' {TENANT} ORDER BY rp.id
            """;

    private static final String[] RECEIPT_HEADERS = {
            "到账编码", "所属项目", "付款方", "金额", "到账时间", "状态", "银行参考号"
    };
    private static final String RECEIPT_SQL = """
            SELECT r.code AS 到账编码, o.name AS 所属项目, pp.name AS 付款方, r.amount AS 金额,
                   r.received_time AS 到账时间, IFNULL(dd.label, r.status) AS 状态, r.bank_reference AS 银行参考号
            FROM channel_receipt r
            LEFT JOIN channel_opportunity o ON o.id = r.opportunity_id
            LEFT JOIN channel_party pp ON pp.id = r.payer_party_id
            LEFT JOIN system_dict_data dd ON dd.dict_type = 'channel_receipt_status'
                 AND dd.value = r.status AND dd.deleted = b'0'
            WHERE r.deleted = b'0' {TENANT} ORDER BY r.id
            """;

    private static final String[] INVOICE_HEADERS = {
            "开票编码", "发票号", "所属项目", "金额", "开票日期", "发票类型", "状态"
    };
    private static final String INVOICE_SQL = """
            SELECT i.code AS 开票编码, i.invoice_no AS 发票号, o.name AS 所属项目, i.amount AS 金额,
                   i.issued_date AS 开票日期,
                   CASE i.invoice_type WHEN 'special' THEN '增值税专用发票' ELSE '增值税普通发票' END AS 发票类型,
                   IFNULL(dd.label, i.status) AS 状态
            FROM channel_invoice i
            LEFT JOIN channel_opportunity o ON o.id = i.opportunity_id
            LEFT JOIN system_dict_data dd ON dd.dict_type = 'channel_invoice_status'
                 AND dd.value = i.status AND dd.deleted = b'0'
            WHERE i.deleted = b'0' {TENANT} ORDER BY i.id
            """;

    private static final String[] DEBT_HEADERS = {
            "渠道", "项目", "成本价", "约定价", "已收", "还欠", "欠款起算日"
    };
    private static final String DEBT_SQL = """
            SELECT d.渠道, d.项目, d.成本价, d.约定价, d.已收, (d.约定价 - d.已收) AS 还欠, d.欠款起算日
            FROM (
                SELECT p.name AS 渠道, o.name AS 项目, o.cost_price AS 成本价, o.agreed_price AS 约定价,
                       IFNULL((SELECT SUM(r.amount) FROM channel_receipt r
                               WHERE r.opportunity_id = o.id AND r.deleted = b'0' AND r.status = 'confirmed'), 0) AS 已收,
                       o.debt_since_date AS 欠款起算日
                FROM channel_opportunity o
                LEFT JOIN channel_party p ON p.id = o.primary_channel_party_id
                WHERE o.deleted = b'0' {TENANT} AND o.debt_exempt = b'0' AND o.agreed_price IS NOT NULL
            ) d
            ORDER BY d.渠道, d.项目
            """;

    private static final String[] REPAY_HEADERS = {
            "渠道", "还款日期", "金额", "方式", "备注"
    };
    private static final String REPAY_SQL = """
            SELECT p.name AS 渠道, r.repaid_date AS 还款日期, r.amount AS 金额,
                   CASE WHEN r.non_cash = b'1' THEN '项目抵债' WHEN r.repay_kind = 'cash' THEN '现金' ELSE r.repay_kind END AS 方式,
                   r.remark AS 备注
            FROM channel_debt_repayment r
            LEFT JOIN channel_party p ON p.id = r.channel_party_id
            WHERE r.deleted = b'0' {TENANT} ORDER BY r.id
            """;
}
