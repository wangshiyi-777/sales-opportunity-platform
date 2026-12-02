package com.company.sales.module.channel.service.importexcel;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.followup.vo.FollowUpSaveReqVO;
import com.company.sales.module.channel.controller.admin.importexcel.vo.ExcelImportResultVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceIssueReqVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceSaveReqVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityPriceReqVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySaveReqVO;
import com.company.sales.module.channel.controller.admin.opportunityparty.vo.OpportunityPartySaveReqVO;
import com.company.sales.module.channel.controller.admin.party.vo.PartySaveReqVO;
import com.company.sales.module.channel.controller.admin.receipt.vo.ReceiptSaveReqVO;
import com.company.sales.module.channel.controller.admin.receiptallocation.vo.ReceiptAllocationSaveReqVO;
import com.company.sales.module.channel.controller.admin.receivableplan.vo.ReceivablePlanSaveReqVO;
import com.company.sales.module.channel.dal.dataobject.importclue.ImportClueDO;
import com.company.sales.module.channel.service.importexcel.ai.InterpretedRow;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.followup.FollowUpService;
import com.company.sales.module.channel.service.invoice.ChannelInvoiceService;
import com.company.sales.module.channel.service.opportunity.ChannelOpportunityAssociationService;
import com.company.sales.module.channel.service.opportunity.OpportunityService;
import com.company.sales.module.channel.service.party.PartyService;
import com.company.sales.module.channel.service.receipt.ReceiptService;
import com.company.sales.module.channel.service.receiptallocation.ReceiptAllocationService;
import com.company.sales.module.channel.service.receivableplan.ReceivablePlanService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.*;

/**
 * Excel 项目进展导入：按「归属 + 客户名称 + 项目名称」识别同一项目，可反复导入，已导入的项目按表更新。
 *
 * <p>列对应：归属→渠道（「太仓电信/季总」：项目归太仓电信，季总是回款通道）；结算方式→招投标/云公司/甄选（甄选即经季总回款）；
 * 客户名称→最终客户；
 * 报价金额/成本报价→成本价；约定金额→约定价；公司签约金额→本方合同（已签）；电信签约金额→渠道/客户合同（已签）；
 * 商机状态/电信商机状态：签约→赢单，作废→不导入（已导入过的改为丢单）；
 * 备注按日期拆成时间线（见 {@link RemarkTimeline}）：每条有内容的记为一次跟进（发生时间取备注日期），
 * 签约、中标、开票、收款的日期用于合同签署日、赢单时间、开票日期、到账日期；找不到时记导入当天并标「日期未知」；
 * 开票金额/收款金额（元）→按差额补登已开票、已到账并核销。金额列（万元）乘以 1 万。
 *
 * <p>历史合同没有签署凭证，导入时直接记为已签署并在备注与时间线注明「Excel 导入」；
 * 其余数据走正式业务接口（权限、金额与状态规则与手工录入一致）。每行独立事务，一行失败不影响其他行。
 */
@Slf4j
@Service
public class ChannelExcelImportService {

    /** 不导入的工作表 */
    public static final Set<String> EXCLUDED_SHEETS = Set.of("培育中心", "短信服务费");
    static final List<String> STAGE_ORDER = List.of("new", "discovery", "proposal", "quotation", "negotiation", "won");
    /**
     * 阶段/结算方式的中文名。注意必须用 HashMap：
     * 库里这些字段可能为 NULL（老数据没填），而 Map.of(...) 是不可变 Map，
     * 对 null key 调 get / getOrDefault 会直接抛 NullPointerException
     * （Excel 导入曾因此整行失败，见 importExcel 的失败行）。
     */
    static final Map<String, String> STAGE_LABEL = toLabelMap("new", "新建", "discovery", "需求沟通", "proposal", "方案",
            "quotation", "报价", "negotiation", "招标/谈判", "won", "赢单", "lost", "丢单");
    static final String REASON = "Excel 导入同步";
    static final String IMPORTED_INVOICE_NO = "原表未记录";
    private static final BigDecimal WAN = new BigDecimal("10000");
    private static final Pattern NUMBER = Pattern.compile("-?\\d+(\\.\\d+)?");
    /** 回款通道（经他回款的项目实际是电信的项目，他会收通道费） */
    static final Set<String> COLLECTION_AGENTS = Set.of("季总");
    /** 备注中的扣点说法，如「扣掉 6 个点」「扣6点」 */
    static final Pattern FEE_POINTS = Pattern.compile("扣(?:掉|除|了)?\\s*(\\d+(?:\\.\\d+)?)\\s*个?\\s*点");
    /** 项目状态中文名（导入结果说明用） */
    static final Map<String, String> PROJECT_STATUS_LABEL = toLabelMap(
            "planned", "未开始", "delivering", "交付中", "accepting", "验收中", "accepted", "已验收",
            "closed", "已关闭", "cancelled", "已取消");

    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private PlatformTransactionManager transactionManager;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private OpportunityService opportunityService;
    @Resource private ChannelOpportunityAssociationService associationService;
    @Resource private PartyService partyService;
    @Resource private FollowUpService followUpService;
    @Resource private ReceivablePlanService receivablePlanService;
    @Resource private ChannelInvoiceService invoiceService;
    @Resource private ReceiptService receiptService;
    @Resource private ReceiptAllocationService allocationService;
    @Resource private ChannelImportBatchService batchService;
    @Resource private ChannelImportClueService clueService;
    @Resource @org.springframework.context.annotation.Lazy private com.company.sales.module.channel.service.delivery.ChannelDeliveryService deliveryService;

    /** 一次导入的共享状态 */
    static class Context {
        /** 已提示过「新建主体」的名称 */
        final java.util.Set<String> announced = new java.util.HashSet<>();
        /** 别名（规范化）→ 规范名称 */
        Map<String, String> aliases = new HashMap<>();
        /** 已有主体：编号、名称 */
        List<Map<String, Object>> parties = new ArrayList<>();
        /** 已提示过「疑似同名」的名称 */
        final java.util.Set<String> similarReported = new java.util.HashSet<>();
        /** 当前行的结果，用于追加校验问题 */
        ExcelImportResultVO.Row out;
    }

    // ============================== 解析 ==============================

    /** Excel 中的一行项目 */
    static class ExcelRow {
        String sheet;
        int rowNo;
        String channel;
        String customer;
        String project;
        String status;
        String companySigned;
        BigDecimal telecomAmount;
        BigDecimal costPrice;
        BigDecimal agreedPrice;
        BigDecimal contractAmount;
        BigDecimal invoiced;
        BigDecimal received;
        /** 留存利润（元）：电信多给我们、存在我们公司的部分 */
        BigDecimal retained;
        String receivedFlag;
        String devStatus;
        String devMode;
        String settlement;
        String latest;
        String remark;
        final List<String> warnings = new ArrayList<>();

        /** 套用别名前的识别键（别名设立之前导入的项目用它找到） */
        String rawKey;

        String key() {
            return norm(channel) + "|" + norm(customer) + "|" + norm(project);
        }

        /** 按别名把客户、渠道换成规范名称 */
        void canonicalize(Map<String, String> aliases) {
            rawKey = key();
            if (aliases.isEmpty()) {
                return;
            }
            if (StrUtil.isNotBlank(channel)) {
                List<String> parts = new ArrayList<>();
                for (String part : allChannels()) {
                    parts.add(aliases.getOrDefault(norm(part), part));
                }
                channel = String.join("/", parts);
            }
            if (StrUtil.isNotBlank(customer)) {
                customer = aliases.getOrDefault(norm(customer), customer.trim());
            }
        }

        String name() {
            String c = customerName();
            return StrUtil.sub(c == null ? project.trim() : c + "-" + project.trim(), 0, 200);
        }

        String customerName() {
            String c = StrUtil.trimToNull(customer);
            return c == null || "无".equals(c) ? null : c;
        }

        /** 归属列拆开的全部名称 */
        List<String> allChannels() {
            List<String> names = new ArrayList<>();
            if (StrUtil.isNotBlank(channel)) {
                for (String part : channel.split("[/／、,，]")) {
                    if (StrUtil.isNotBlank(part)) {
                        names.add(part.trim());
                    }
                }
            }
            return names;
        }

        /** 项目归属渠道：去掉回款通道（如「太仓电信/季总」只取太仓电信）；只写了季总时季总就是归属 */
        List<String> channels() {
            List<String> names = allChannels();
            List<String> owners = names.stream().filter(name -> !COLLECTION_AGENTS.contains(name)).toList();
            return owners.isEmpty() ? names : new ArrayList<>(owners);
        }

        /** 结算方式：招投标 / 云公司 / 甄选（经季总） */
        String settlementMethod() {
            String text = StrUtil.trimToEmpty(settlement);
            if (text.contains("甄选")) {
                return "selection";
            }
            if (text.contains("招投标") || text.contains("招标")) {
                return "bidding";
            }
            if (text.contains("云公司")) {
                return "cloud";
            }
            return null;
        }

        /** 回款通道：归属或结算方式里出现季总，或结算方式为甄选 */
        String collectionAgent() {
            for (String name : allChannels()) {
                if (COLLECTION_AGENTS.contains(name)) {
                    return name;
                }
            }
            String text = StrUtil.trimToEmpty(settlement);
            for (String agent : COLLECTION_AGENTS) {
                if (text.contains(agent)) {
                    return agent;
                }
            }
            return text.contains("甄选") ? COLLECTION_AGENTS.iterator().next() : null;
        }

        boolean voided() {
            return "作废".equals(StrUtil.trim(status));
        }

        boolean companySigned() {
            return "签约".equals(StrUtil.trim(companySigned));
        }

        String targetStage() {
            String s = StrUtil.trimToEmpty(status);
            if ("签约".equals(s) || companySigned()) {
                return "won";
            }
            if (Set.of("开发完成", "已完成").contains(s)) {
                return "negotiation";
            }
            return costPrice != null ? "quotation" : "discovery";
        }

        String followUpContent() {
            List<String> parts = new ArrayList<>();
            if (StrUtil.isNotBlank(latest)) {
                parts.add("最新进展：" + latest.trim());
            }
            if (StrUtil.isNotBlank(remark)) {
                parts.add("备注：" + remark.trim());
            }
            return parts.isEmpty() ? null : StrUtil.sub(String.join("\n", parts), 0, 4000);
        }

        String opportunityRemark() {
            List<String> parts = new ArrayList<>();
            parts.add("Excel 导入（" + sheet + " 第 " + rowNo + " 行）");
            if (StrUtil.isNotBlank(devMode)) {
                parts.add("开发模式：" + devMode.trim());
            }
            if (StrUtil.isNotBlank(devStatus)) {
                parts.add("开发状态：" + devStatus.trim());
            }
            if (StrUtil.isNotBlank(settlement)) {
                parts.add("结算方式：" + settlement.trim());
            }
            return String.join("；", parts);
        }
    }

    static String norm(String value) {
        return value == null ? "" : value.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }

    public List<ExcelRow> parse(InputStream input, List<String> skippedSheets) {
        try (Workbook workbook = WorkbookFactory.create(input)) {
            List<ExcelRow> rows = new ArrayList<>();
            DataFormatter formatter = new DataFormatter();
            for (Sheet sheet : workbook) {
                String name = sheet.getSheetName().trim();
                if (EXCLUDED_SHEETS.contains(name)) {
                    skippedSheets.add(name + "（按约定不导入）");
                    continue;
                }
                Row header = sheet.getRow(sheet.getFirstRowNum());
                Map<String, Integer> columns = header == null ? Map.of() : headerIndex(header, formatter);
                Integer projectColumn = column(columns, "项目名称");
                if (projectColumn == null) {
                    skippedSheets.add(name + "（没有「项目名称」列）");
                    continue;
                }
                for (int index = sheet.getFirstRowNum() + 1; index <= sheet.getLastRowNum(); index++) {
                    Row row = sheet.getRow(index);
                    String project = text(row, projectColumn, formatter);
                    if (StrUtil.isBlank(project)) {
                        continue;
                    }
                    ExcelRow item = new ExcelRow();
                    item.sheet = name;
                    item.rowNo = index + 1;
                    item.project = project.trim();
                    item.channel = text(row, column(columns, "归属"), formatter);
                    item.customer = text(row, column(columns, "客户名称"), formatter);
                    item.status = text(row, column(columns, "商机状态", "电信商机状态"), formatter);
                    item.companySigned = text(row, column(columns, "公司签约"), formatter);
                    item.devStatus = text(row, column(columns, "公司进展", "状态"), formatter);
                    item.devMode = text(row, column(columns, "开发模式"), formatter);
                    item.settlement = text(row, column(columns, "结算方式"), formatter);
                    item.latest = text(row, column(columns, "最新进展"), formatter);
                    item.remark = text(row, column(columns, "备注"), formatter);
                    item.receivedFlag = text(row, column(columns, "是否收款"), formatter);
                    item.telecomAmount = wan(item, "电信签约金额", row, column(columns, "电信签约金额（万元）"), formatter);
                    item.costPrice = wan(item, "成本价", row, column(columns, "报价金额（万元）", "成本报价（万元）"), formatter);
                    item.agreedPrice = wan(item, "约定价", row, column(columns, "约定金额（万元）"), formatter);
                    item.contractAmount = wan(item, "公司签约金额", row, column(columns, "公司签约金额（万元）"), formatter);
                    item.invoiced = yuan(item, "开票金额", row, column(columns, "开票金额"), formatter);
                    item.received = yuan(item, "收款金额", row, column(columns, "收款金额"), formatter);
                    // 留存利润与旁边几列一样按万元填写；数值很大（≥1000）时按元理解
                    BigDecimal retained = number(item, "留存利润", row, column(columns, "留存利润（万元）", "留存利润"), formatter);
                    if (retained != null && retained.signum() > 0) {
                        item.retained = (retained.compareTo(new BigDecimal("1000")) < 0 ? retained.multiply(WAN) : retained)
                                .setScale(2, RoundingMode.HALF_UP);
                    }
                    if (item.companySigned() && item.contractAmount == null) {
                        item.warnings.add("标了公司签约但公司签约金额为空，只记为赢单、不建本方合同"
                                + (item.invoiced != null || item.received != null ? "，本行的开票、收款也没有登记" : "")
                                + "；补上公司签约金额后重新导入即可");
                    }
                    if ("是".equals(StrUtil.trim(item.receivedFlag)) && item.received == null) {
                        item.warnings.add("标了已收款但收款金额为空，未登记到账");
                    }
                    validateAmounts(item);
                    rows.add(item);
                }
            }
            return rows;
        } catch (IOException | RuntimeException error) {
            if (error instanceof ServiceException serviceException) {
                throw serviceException;
            }
            log.warn("[parse][Excel 解析失败] {}", error.getMessage());
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "无法读取 Excel，请确认是 .xlsx/.xls 文件：" + error.getMessage());
        }
    }

    /** 金额校验：收款大于开票、单位疑似写错（万元列写成元、元列写成万元） */
    static void validateAmounts(ExcelRow item) {
        if (item.received != null && item.invoiced != null && item.received.compareTo(item.invoiced) > 0) {
            item.warnings.add("收款 " + money(item.received) + " 大于开票 " + money(item.invoiced) + "，先收款后开票？请核对");
        }
        BigDecimal tenMillion = new BigDecimal("10000000");
        Map<String, BigDecimal> wanColumns = new LinkedHashMap<>();
        wanColumns.put("成本价", item.costPrice);
        wanColumns.put("约定价", item.agreedPrice);
        wanColumns.put("公司签约金额", item.contractAmount);
        wanColumns.put("电信签约金额", item.telecomAmount);
        wanColumns.forEach((label, value) -> {
            if (value != null && value.compareTo(tenMillion) > 0) {
                item.warnings.add(label + "折合 " + money(value) + "，超过 1000 万，这一列单位是万元，是不是填成了元？");
            }
        });
        for (Map.Entry<String, BigDecimal> entry : Map.of("开票金额", item.invoiced == null ? BigDecimal.ZERO : item.invoiced,
                "收款金额", item.received == null ? BigDecimal.ZERO : item.received).entrySet()) {
            BigDecimal value = entry.getValue();
            if (value.signum() > 0 && value.compareTo(new BigDecimal("100")) < 0) {
                item.warnings.add(entry.getKey() + "只有 " + value.toPlainString() + " 元，这一列单位是元，是不是填成了万元？");
            } else if (value.compareTo(tenMillion) > 0) {
                item.warnings.add(entry.getKey() + " " + money(value) + " 超过 1000 万，请核对");
            }
        }
    }

    public static Map<String, Integer> headerIndex(Row header, DataFormatter formatter) {
        Map<String, Integer> columns = new HashMap<>();
        for (Cell cell : header) {
            String title = formatter.formatCellValue(cell);
            if (StrUtil.isNotBlank(title)) {
                columns.putIfAbsent(title.replaceAll("\\s+", "").replace("(", "（").replace(")", "）"), cell.getColumnIndex());
            }
        }
        return columns;
    }

    public static Integer column(Map<String, Integer> columns, String... titles) {
        for (String title : titles) {
            Integer index = columns.get(title);
            if (index != null) {
                return index;
            }
        }
        return null;
    }

    public static String text(Row row, Integer column, DataFormatter formatter) {
        if (row == null || column == null) {
            return null;
        }
        Cell cell = row.getCell(column);
        if (cell == null) {
            return null;
        }
        if (cell.getCellType() == CellType.FORMULA) {
            return switch (cell.getCachedFormulaResultType()) {
                case NUMERIC -> BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
                case STRING -> StrUtil.trimToNull(cell.getStringCellValue());
                default -> null;
            };
        }
        if (cell.getCellType() == CellType.NUMERIC) {
            return BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
        }
        return StrUtil.trimToNull(formatter.formatCellValue(cell));
    }

    /** 金额：数字直接取；文本取第一个数字并提示（如「19.89/15.13」「第一年4.7」） */
    private static BigDecimal number(ExcelRow item, String label, Row row, Integer column, DataFormatter formatter) {
        String value = text(row, column, formatter);
        if (value == null) {
            return null;
        }
        String plain = value.replace(",", "").trim();
        try {
            return new BigDecimal(plain);
        } catch (NumberFormatException notPlain) {
            Matcher matcher = NUMBER.matcher(plain);
            if (matcher.find()) {
                BigDecimal first = new BigDecimal(matcher.group());
                item.warnings.add(label + "原文为「" + value + "」，取 " + first.stripTrailingZeros().toPlainString());
                return first;
            }
            item.warnings.add(label + "「" + value + "」不是数字，已忽略");
            return null;
        }
    }

    private static BigDecimal wan(ExcelRow item, String label, Row row, Integer column, DataFormatter formatter) {
        BigDecimal value = number(item, label, row, column, formatter);
        return value == null ? null : value.multiply(WAN).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal yuan(ExcelRow item, String label, Row row, Integer column, DataFormatter formatter) {
        BigDecimal value = number(item, label, row, column, formatter);
        return value == null || value.signum() == 0 ? null : value.setScale(2, RoundingMode.HALF_UP);
    }

    // ============================== 导入 ==============================

    public ExcelImportResultVO importExcel(InputStream input, boolean preview) {
        try {
            return importExcel(input.readAllBytes(), "upload.xlsx", preview);
        } catch (IOException error) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "无法读取 Excel：" + error.getMessage());
        }
    }

    /**
     * 导入：预览不写数据；真正导入时记下导入批次、逐项变化和导入前后的欠款，可在「导入记录」查看与撤回。
     */
    public ExcelImportResultVO importExcel(byte[] bytes, String fileName, boolean preview) {
        businessGuard.requirePermission("channel:opportunity:import");
        String hash = SecureUtil.sha256().digestHex(bytes);
        ExcelImportResultVO result = new ExcelImportResultVO();
        result.setPreview(preview);
        result.setDuplicateOf(batchService.duplicateOf(hash));
        List<ExcelRow> rows = parse(new java.io.ByteArrayInputStream(bytes), result.getSkippedSheets());
        result.setExcelTotals(excelTotals(rows));
        Map<String, Object> debtBefore = preview ? null : batchService.debtSnapshot();
        ImportJournal journal = preview ? null : ImportJournal.start();
        try {
            importRows(rows, result, preview);
        } finally {
            if (journal != null) {
                ImportJournal.stop();
            }
        }
        result.setStats(stats(result));
        if (!preview) {
            Map<String, Object> debtAfter = batchService.debtSnapshot();
            result.setDebtBefore(debtBefore);
            result.setDebtAfter(debtAfter);
            result.setBatchId(batchService.save(fileName, hash, result, journal.changes, debtBefore, debtAfter));
            fillClueAdvice(result);
        }
        return result;
    }

    /**
     * 草稿提交 / 预演：把用户确认后的标准结构交给现有写入流程（不另写一套写入）。
     */
    public ExcelImportResultVO importInterpreted(List<InterpretedRow> interpreted, String fileName, String hash, boolean preview) {
        businessGuard.requirePermission("channel:opportunity:import");
        ExcelImportResultVO result = new ExcelImportResultVO();
        result.setPreview(preview);
        List<ExcelRow> rows = new ArrayList<>();
        Map<String, RemarkTimeline.Result> timelines = new LinkedHashMap<>();
        for (InterpretedRow item : interpreted) {
            ExcelRow row = toExcelRow(item);
            rows.add(row);
            timelines.putIfAbsent(row.key(), toTimeline(item));
        }
        Map<String, Object> debtBefore = preview ? null : batchService.debtSnapshot();
        ImportJournal journal = preview ? null : ImportJournal.start();
        try {
            importRows(rows, timelines, result, preview);
        } finally {
            if (journal != null) {
                ImportJournal.stop();
            }
        }
        result.setStats(stats(result));
        if (!preview) {
            Map<String, Object> debtAfter = batchService.debtSnapshot();
            result.setDebtBefore(debtBefore);
            result.setDebtAfter(debtAfter);
            result.setBatchId(batchService.save(fileName, hash, result, journal.changes, debtBefore, debtAfter));
            fillClueAdvice(result);
        }
        return result;
    }

    /** 标准结构 → ExcelRow（写入流程的入参） */
    private static ExcelRow toExcelRow(InterpretedRow row) {
        ExcelRow excel = new ExcelRow();
        excel.sheet = row.getSheet();
        excel.rowNo = row.getRowNo() == null ? 0 : row.getRowNo();
        excel.customer = row.getCustomer();
        excel.project = row.getProject();
        // 归属优先用原表原文：识别项目的键按「归属|客户|项目名」，AI 重排过渠道顺序就对不上已有项目
        if (StrUtil.isNotBlank(row.getChannelText())) {
            excel.channel = row.getChannelText();
        } else {
            List<String> channels = new ArrayList<>(row.getChannels() == null ? List.of() : row.getChannels());
            if (StrUtil.isNotBlank(row.getCollectionAgent())) {
                channels.add(row.getCollectionAgent());
            }
            excel.channel = String.join("/", channels);
        }
        excel.latest = row.getLatest();
        excel.remark = row.getRemark();
        excel.devMode = row.getDevMode();
        excel.devStatus = row.getDevStatus();
        excel.companySigned = Boolean.TRUE.equals(row.getCompanySigned()) ? "签约" : "未签约";
        // 阶段回填：按现有 targetStage 的口径
        excel.status = switch (StrUtil.blankToDefault(row.getStage(), "")) {
            case "won" -> "签约";
            case "negotiation" -> "开发完成";
            case "lost" -> "作废";
            default -> "";
        };
        excel.telecomAmount = row.getTelecomAmount();
        excel.costPrice = row.getCostPrice();
        excel.agreedPrice = row.getAgreedPrice();
        excel.contractAmount = row.getContractAmount();
        excel.invoiced = row.getInvoiced();
        excel.received = row.getReceived();
        excel.retained = row.getRetained();
        excel.settlement = switch (StrUtil.blankToDefault(row.getSettlementMethod(), "")) {
            case "bidding" -> "招投标";
            case "cloud" -> "云公司";
            case "selection" -> "甄选";
            default -> "";
        };
        return excel;
    }

    /** 标准结构 → 时间线（供写入流程；日期解析失败按无日期处理） */
    private static RemarkTimeline.Result toTimeline(InterpretedRow row) {
        RemarkTimeline.Result result = new RemarkTimeline.Result();
        // 备注原文里没带日期的部分（如「已完结」）与整体说明照旧记成跟进，避免 AI 路径丢掉
        RemarkTimeline.Result parsed = RemarkTimeline.parse(row.getRemark(), LocalDate.now(), Map.of());
        result.undated = parsed.undated;
        result.notes.addAll(parsed.notes);
        for (InterpretedRow.Timeline item : row.getTimeline() == null ? List.<InterpretedRow.Timeline>of() : row.getTimeline()) {
            RemarkTimeline.Entry entry = new RemarkTimeline.Entry();
            entry.date = date(item.getDate());
            entry.dateText = item.getDateText();
            entry.text = item.getText();
            entry.kind = item.getKind();
            entry.amount = item.getAmount();
            result.entries.add(entry);
        }
        for (InterpretedRow.Clue item : row.getClues() == null ? List.<InterpretedRow.Clue>of() : row.getClues()) {
            RemarkTimeline.Clue clue = new RemarkTimeline.Clue();
            clue.type = item.getType();
            clue.text = item.getText();
            clue.date = date(item.getDate());
            clue.value = item.getPoints();
            result.clues.add(clue);
        }
        return result;
    }

    private static LocalDate date(String text) {
        try {
            return StrUtil.isBlank(text) ? null : LocalDate.parse(text.trim());
        } catch (RuntimeException error) {
            return null;
        }
    }

    /** 整批导入完成后统一算一次「采纳后会做什么」（共用一份欠款明细） */
    private void fillClueAdvice(ExcelImportResultVO result) {
        List<ImportClueDO> clues = new ArrayList<>();
        for (ExcelImportResultVO.Row out : result.getRows()) {
            for (ExcelImportResultVO.ClueItem item : out.getClues()) {
                if (item.getId() == null) {
                    continue;
                }
                clues.add(ImportClueDO.builder().id(item.getId()).opportunityId(out.getOpportunityId())
                        .clueType(item.getType()).clueText(item.getText()).clueDate(item.getDate())
                        .clueValue(item.getValue()).build());
            }
        }
        if (clues.isEmpty()) {
            return;
        }
        Map<Long, ChannelImportClueService.Advice> advice = clueService.adviceFor(clues);
        for (ExcelImportResultVO.Row out : result.getRows()) {
            for (ExcelImportResultVO.ClueItem item : out.getClues()) {
                ChannelImportClueService.Advice found = item.getId() == null ? null : advice.get(item.getId());
                if (found != null) {
                    item.setSuggestion(found.suggestion);
                    item.setAdoptable(found.adoptable);
                    item.setBlocker(found.blocker);
                }
            }
        }
    }

    /** 按变化说明归类计数：新项目、阶段推进、新签合同、新开票、新回款、价格变化、跟进 */
    /**
     * 本次导入「Excel 侧」的合计：合同额、已收、还欠，按渠道分。
     *
     * <p>系统做主账本以后，迁移是否算完成就看这张表和系统当前合计对不对得上
     * （见 {@code ChannelReconcileService}）。
     */
    private static Map<String, Object> excelTotals(List<ExcelRow> rows) {
        BigDecimal contract = BigDecimal.ZERO;
        BigDecimal received = BigDecimal.ZERO;
        // 欠款只看「商机状态 = 签约」的行：前道已经签完、还没跟我们签的，也欠着；未签约/跟进中的报价不算欠款
        BigDecimal owedAgreed = BigDecimal.ZERO;
        BigDecimal owedReceived = BigDecimal.ZERO;
        Map<String, BigDecimal[]> byChannel = new LinkedHashMap<>();
        for (ExcelRow row : rows) {
            BigDecimal rowContract = row.contractAmount == null ? BigDecimal.ZERO : row.contractAmount;
            BigDecimal rowReceived = row.received == null ? BigDecimal.ZERO : row.received;
            BigDecimal rowAgreed = row.agreedPrice == null ? BigDecimal.ZERO : row.agreedPrice;
            contract = contract.add(rowContract);
            received = received.add(rowReceived);
            boolean won = "签约".equals(StrUtil.trim(row.status)) || row.companySigned();
            String name = StrUtil.isBlank(row.channel) ? "未指定渠道" : row.channel;
            BigDecimal[] cell = byChannel.computeIfAbsent(name,
                    key -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
            cell[0] = cell[0].add(rowContract);
            cell[1] = cell[1].add(rowReceived);
            if (won) {
                owedAgreed = owedAgreed.add(rowAgreed);
                owedReceived = owedReceived.add(rowReceived);
                cell[2] = cell[2].add(rowAgreed);
                cell[3] = cell[3].add(rowReceived);
            }
        }
        Map<String, Object> totals = new LinkedHashMap<>();
        totals.put("contract", contract);
        totals.put("received", received);
        totals.put("owed", owedAgreed.subtract(owedReceived));
        List<Map<String, Object>> channels = new ArrayList<>();
        byChannel.forEach((name, cell) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("channel", name);
            item.put("contract", cell[0]);
            item.put("received", cell[1]);
            item.put("owed", cell[2].subtract(cell[3]));
            channels.add(item);
        });
        totals.put("byChannel", channels);
        return totals;
    }

    private static Map<String, Integer> stats(ExcelImportResultVO result) {
        Map<String, Integer> stats = new LinkedHashMap<>();
        for (String key : List.of("新项目", "阶段推进", "新签合同", "新开票", "新回款", "价格变化", "结算/回款通道", "跟进")) {
            stats.put(key, 0);
        }
        for (ExcelImportResultVO.Row out : result.getRows()) {
            if ("fail".equals(out.getAction())) {
                continue;
            }
            for (String change : out.getChanges()) {
                String key = change.startsWith("新建商机") ? "新项目"
                        : change.startsWith("阶段") ? "阶段推进"
                        : change.startsWith("新建本方合同") || change.startsWith("新建电信与客户合同") ? "新签合同"
                        : change.startsWith("补登已开票") ? "新开票"
                        : change.startsWith("补登已到账") ? "新回款"
                        : change.startsWith("成本价") || change.startsWith("留存利润") ? "价格变化"
                        : change.startsWith("结算方式") || change.startsWith("回款通道") ? "结算/回款通道"
                        : change.startsWith("记录跟进") ? "跟进" : null;
                if (key != null) {
                    stats.merge(key, 1, Integer::sum);
                }
            }
        }
        return stats;
    }

    private void importRows(List<ExcelRow> rows, ExcelImportResultVO result, boolean preview) {
        Map<String, RemarkTimeline.Result> timelines = new LinkedHashMap<>();
        for (ExcelRow row : rows) {
            timelines.putIfAbsent(row.key(), RemarkTimeline.parse(row.remark, LocalDate.now(), fixes(row.key())));
        }
        importRows(rows, timelines, result, preview);
    }

    /** 时间线由外部传入（规则解析或标准结构转换而来） */
    private void importRows(List<ExcelRow> rows, Map<String, RemarkTimeline.Result> timelines, ExcelImportResultVO result, boolean preview) {
        Map<String, ExcelRow> seen = new LinkedHashMap<>();
        Context announced = new Context();
        announced.aliases = aliases();
        announced.parties = jdbcTemplate.queryForList("SELECT id, name FROM channel_party WHERE tenant_id=? AND deleted=0", tenant());
        for (ExcelRow row : rows) {
            row.canonicalize(announced.aliases);
        }
        // 时间线是按「套别名前的键」建的，套别名后行键可能变，这里按两种键都找一遍
        Map<String, RemarkTimeline.Result> resolved = new LinkedHashMap<>();
        for (ExcelRow row : rows) {
            RemarkTimeline.Result timeline = timelines.get(row.key());
            if (timeline == null && row.rawKey != null) {
                timeline = timelines.get(row.rawKey);
            }
            if (timeline != null) {
                resolved.put(row.key(), timeline);
            }
        }
        for (ExcelRow row : rows) {
            ExcelImportResultVO.Row out = new ExcelImportResultVO.Row();
            announced.out = out;
            out.setSheet(row.sheet);
            out.setRowNo(row.rowNo);
            out.setName(row.name());
            out.getWarnings().addAll(row.warnings);
            result.getRows().add(out);
            ExcelRow duplicate = seen.putIfAbsent(row.key(), row);
            if (duplicate != null) {
                out.setAction("skip");
                out.setError("与「" + duplicate.sheet + "」第 " + duplicate.rowNo + " 行是同一项目（归属、客户、项目名称相同），以先出现的为准");
                continue;
            }
            int mark = ImportJournal.mark();
            try {
                if (preview) {
                    apply(row, resolved.get(row.key()), out, true, announced);
                } else {
                    new TransactionTemplate(transactionManager).executeWithoutResult(status -> apply(row, resolved.get(row.key()), out, false, announced));
                }
            } catch (RuntimeException error) {
                ImportJournal.rollbackTo(mark);
                out.setAction("fail");
                out.setChanges(new ArrayList<>());
                String message = error.getMessage();
                // NPE 等异常的 message 常为 null，只打类名没法定位：带上首个业务栈帧，方便查是哪一行
                if (message == null) {
                    StackTraceElement[] trace = error.getStackTrace();
                    StackTraceElement mine = java.util.Arrays.stream(trace)
                            .filter(e -> e.getClassName().startsWith("com.company.sales.module.channel"))
                            .findFirst().orElse(trace.length > 0 ? trace[0] : null);
                    message = error.getClass().getSimpleName()
                            + (mine == null ? "" : "（" + mine.getClassName().substring(mine.getClassName().lastIndexOf('.') + 1)
                            + ".java:" + mine.getLineNumber() + "）");
                }
                out.setError(message);
                log.warn("[importExcel][{} 第 {} 行 {} 失败] {}", row.sheet, row.rowNo, row.name(), out.getError(), error);
            }
        }
        for (ExcelImportResultVO.Row out : result.getRows()) {
            switch (out.getAction()) {
                case "create" -> result.setCreated(result.getCreated() + 1);
                case "update" -> result.setUpdated(result.getUpdated() + 1);
                case "unchanged" -> result.setUnchanged(result.getUnchanged() + 1);
                case "skip" -> result.setSkipped(result.getSkipped() + 1);
                default -> result.setFailed(result.getFailed() + 1);
            }
        }
        // 整批导入结束后只重推一次（每行都跑会把待匹配仓库和候选反复打几十遍分）
        if (!preview) {
            deliveryService.resuggestDevRepositories();
        }
        result.setTotal(result.getRows().size());
        for (ExcelImportResultVO.Row out : result.getRows()) {
            result.setDoubtfulCount(result.getDoubtfulCount() + (int) out.getTimeline().stream().filter(item -> Boolean.TRUE.equals(item.getDoubtful())).count());
            result.setClueCount(result.getClueCount() + out.getClues().size());
            result.setUnknownDateCount(result.getUnknownDateCount() + out.getUnknownDates());
        }
        result.setMissingProjects(missingProjects(seen.keySet(), rows));
    }

    /**
     * 上次导入有、这次表里没有的项目（只看导入建的、未丢单的）：只列出，不自动处理。
     */
    private List<ExcelImportResultVO.MissingProject> missingProjects(java.util.Set<String> keys, List<ExcelRow> rows) {
        java.util.Set<String> present = new java.util.HashSet<>(keys);
        rows.forEach(row -> present.add(row.rawKey));
        List<ExcelImportResultVO.MissingProject> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT id, name, stage, import_key FROM channel_opportunity WHERE tenant_id=?"
                + " AND deleted=0 AND import_key IS NOT NULL AND stage<>'lost' ORDER BY id", tenant())) {
            if (present.contains((String) row.get("import_key"))) {
                continue;
            }
            ExcelImportResultVO.MissingProject item = new ExcelImportResultVO.MissingProject();
            item.setOpportunityId(((Number) row.get("id")).longValue());
            item.setName((String) row.get("name"));
            item.setStage((String) row.get("stage"));
            item.setCanMarkLost(!"won".equals(row.get("stage")));
            result.add(item);
        }
        return result;
    }

    /** 表里已没有的项目，确认后标记丢单（已赢单的不能改） */
    public int markLost(List<Long> ids, String reason) {
        businessGuard.requirePermission("channel:opportunity:import");
        int count = 0;
        for (Long id : ids) {
            String stage = jdbcTemplate.queryForList("SELECT stage FROM channel_opportunity WHERE id=? AND tenant_id=? AND deleted=0",
                    String.class, id, tenant()).stream().findFirst().orElse(null);
            if (stage == null || "won".equals(stage) || "lost".equals(stage)) {
                continue;
            }
            new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                    changeStage(id, "lost", StrUtil.blankToDefault(reason, "Excel 表中已没有此项目")));
            count++;
        }
        return count;
    }

    /** 名称别名（规范化）→ 规范名称 */
    private Map<String, String> aliases() {
        Map<String, String> result = new HashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT alias, canonical_name FROM channel_name_alias WHERE tenant_id=?"
                + " AND deleted=0 AND kind='party'", tenant())) {
            result.put((String) row.get("alias"), (String) row.get("canonical_name"));
        }
        return result;
    }

    /** 确认两个名称是同一个客户/渠道：以后导入时把别名换成规范名称 */
    public void saveAlias(String alias, String canonicalName) {
        businessGuard.requirePermission("channel:opportunity:import");
        if (StrUtil.isBlank(alias) || StrUtil.isBlank(canonicalName) || norm(alias).equals(norm(canonicalName))) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "别名和规范名称不能为空，也不能相同");
        }
        List<Long> party = jdbcTemplate.queryForList("SELECT id FROM channel_party WHERE tenant_id=? AND deleted=0 AND name=? LIMIT 1",
                Long.class, tenant(), canonicalName.trim());
        String actor = businessGuard.actor().toString();
        int updated = jdbcTemplate.update("UPDATE channel_name_alias SET canonical_name=?, party_id=?, deleted=0, updater=?"
                        + " WHERE tenant_id=? AND kind='party' AND alias=?", canonicalName.trim(), party.isEmpty() ? null : party.get(0), actor,
                tenant(), norm(alias));
        if (updated == 0) {
            jdbcTemplate.update("INSERT INTO channel_name_alias(kind, alias, canonical_name, party_id, creator, updater, tenant_id)"
                    + " VALUES('party',?,?,?,?,?,?)", norm(alias), canonicalName.trim(), party.isEmpty() ? null : party.get(0), actor, actor, tenant());
        }
    }

    /** 把一行同步到系统；dryRun 时只计算会发生的变化，不写数据 */
    void apply(ExcelRow row, RemarkTimeline.Result timeline, ExcelImportResultVO.Row out, boolean dryRun, Context announced) {
        List<String> changes = out.getChanges();
        Map<String, Object> existing = findByKey(row.key());
        if (existing == null && row.rawKey != null && !row.rawKey.equals(row.key())) {
            // 设别名之前按原写法导入的项目：找到后改用规范名称的识别键
            existing = findByKey(row.rawKey);
            if (existing != null && !dryRun && findByKey(row.key()) == null) {
                jdbcTemplate.update("UPDATE channel_opportunity SET import_key=? WHERE id=? AND tenant_id=?", row.key(), existing.get("id"), tenant());
            }
        }
        if (existing == null && row.voided()) {
            out.setAction("skip");
            out.setError("作废，不导入");
            return;
        }
        Long opportunityId = existing == null ? null : ((Number) existing.get("id")).longValue();
        String stage = existing == null ? "new" : (String) existing.get("stage");
        out.setImportKey(row.key());
        ImportJournal.row(opportunityId, row.key());
        Map<String, String> usedFor = new HashMap<>();
        if (row.voided()) {
            // 之前导入过、现在表中作废：只把商机改为丢单
            out.setOpportunityId(opportunityId);
            syncStage(row, opportunityId, stage, null, dryRun, changes, out.getWarnings());
            out.setAction(changes.isEmpty() ? "unchanged" : "update");
            return;
        }
        RemarkTimeline.Entry signEntry = timeline.latest(RemarkTimeline.SIGN);
        RemarkTimeline.Entry wonEntry = timeline.latest(RemarkTimeline.WON);

        // 1. 主体与商机
        List<String> channels = row.channels();
        List<Long> channelIds = new ArrayList<>();
        for (String channel : channels) {
            channelIds.add(party(channel, dryRun, changes, announced));
        }
        Long customerId = row.customerName() == null ? null : party(row.customerName(), dryRun, changes, announced);
        String agent = row.collectionAgent();
        Long collectionId = agent == null ? null : party(agent, dryRun, changes, announced);
        if (existing == null) {
            changes.add("新建商机「" + row.name() + "」" + (channels.isEmpty() ? "" : "，渠道 " + String.join("、", channels))
                    + (row.retained == null ? "" : "，留存利润 " + money(row.retained))
                    + (agent == null ? "" : "，经" + agent + "回款"));
            if (!dryRun) {
                OpportunitySaveReqVO request = new OpportunitySaveReqVO();
                request.setCode("XLS-" + SecureUtil.md5(row.key()).substring(0, 12).toUpperCase(Locale.ROOT));
                request.setName(row.name());
                request.setOwnerUserId(businessGuard.actor());
                request.setCurrency("CNY");
                request.setPrimaryChannelPartyId(channelIds.isEmpty() ? null : channelIds.get(0));
                request.setRemark(row.opportunityRemark());
                opportunityId = opportunityService.createOpportunity(request);
                if (row.costPrice != null || row.agreedPrice != null) {
                    OpportunityPriceReqVO prices = new OpportunityPriceReqVO();
                    prices.setId(opportunityId);
                    prices.setLockVersion(lockVersion(opportunityId));
                    prices.setCostPrice(row.costPrice);
                    prices.setAgreedPrice(row.agreedPrice);
                    opportunityService.updatePrices(prices);
                }
                if (row.settlementMethod() != null || collectionId != null) {
                    var settlement = new com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySettlementReqVO();
                    settlement.setId(opportunityId);
                    settlement.setLockVersion(lockVersion(opportunityId));
                    settlement.setSettlementMethod(row.settlementMethod());
                    settlement.setCollectionPartyId(collectionId);
                    opportunityService.updateSettlement(settlement);
                }
                if (row.retained != null) {
                    jdbcTemplate.update("UPDATE channel_opportunity SET retained_profit=? WHERE id=? AND tenant_id=?", row.retained, opportunityId, tenant());
                }
                ImportJournal.row(opportunityId, row.key());
                ImportJournal.add("create_opportunity", "opportunity", opportunityId, null, Map.of("name", row.name()), "新建商机「" + row.name() + "」");
                jdbcTemplate.update("UPDATE channel_opportunity SET import_key=? WHERE id=? AND tenant_id=?", row.key(), opportunityId, tenant());
                for (int index = 1; index < channelIds.size(); index++) {
                    link(opportunityId, channelIds.get(index), "channel");
                }
                if (customerId != null) {
                    link(opportunityId, customerId, "end_customer");
                }
            }
        } else {
            out.setOpportunityId(opportunityId);
            syncSettlement(row, existing, opportunityId, collectionId, agent, dryRun, changes);
            BigDecimal retained = (BigDecimal) existing.get("retained_profit");
            if (row.retained != null && !same(retained, row.retained)) {
                changes.add("留存利润 " + money(retained) + " → " + money(row.retained));
                if (!dryRun) {
                    jdbcTemplate.update("UPDATE channel_opportunity SET retained_profit=?, lock_version=lock_version+1 WHERE id=? AND tenant_id=?",
                            row.retained, opportunityId, tenant());
                    ImportJournal.add("retained", "opportunity", opportunityId, nullable("retainedProfit", retained),
                            nullable("retainedProfit", row.retained), "留存利润");
                }
            }
            BigDecimal cost = (BigDecimal) existing.get("cost_price");
            BigDecimal agreed = (BigDecimal) existing.get("agreed_price");
            BigDecimal newCost = row.costPrice == null ? cost : row.costPrice;
            BigDecimal newAgreed = row.agreedPrice == null ? agreed : row.agreedPrice;
            if (!same(cost, newCost) || !same(agreed, newAgreed)) {
                changes.add("成本价 " + money(cost) + " → " + money(newCost) + "，约定价 " + money(agreed) + " → " + money(newAgreed));
                if (!dryRun) {
                    OpportunityPriceReqVO prices = new OpportunityPriceReqVO();
                    prices.setId(opportunityId);
                    prices.setLockVersion(lockVersion(opportunityId));
                    prices.setCostPrice(newCost);
                    prices.setAgreedPrice(newAgreed);
                    opportunityService.updatePrices(prices);
                    ImportJournal.add("price", "opportunity", opportunityId, nullable("costPrice", cost, "agreedPrice", agreed),
                            nullable("costPrice", newCost, "agreedPrice", newAgreed), "成本价/约定价");
                }
            }
        }
        out.setOpportunityId(opportunityId);

        // 2. 阶段（赢单时间取备注里的中标/签约日期）
        RemarkTimeline.Entry wonDate = wonEntry != null ? wonEntry : signEntry;
        if (syncStage(row, opportunityId, stage, wonDate == null ? null : wonDate.date, dryRun, changes, out.getWarnings()) && wonDate != null) {
            usedFor.put(wonDate.hash, "赢单时间");
        }

        // 3. 跟进：备注每条有内容的记一次（发生时间取备注日期），没有日期的文字合成一条
        syncFollowUps(row, timeline, opportunityId, dryRun, changes);

        // 4. 合同
        boolean won = "won".equals(row.targetStage());
        Long primaryChannel = channelIds.isEmpty() ? null : channelIds.get(0);
        if (won && row.telecomAmount != null) {
            RemarkTimeline.Entry date = wonEntry != null ? wonEntry : signEntry;
            if (syncContract(opportunityId, "upstream", row.telecomAmount, primaryChannel, date == null ? null : date.date,
                    dryRun, changes, out.getWarnings()) != null && date != null) {
                usedFor.merge(date.hash, "电信合同签署日", (a, b) -> a + "、" + b);
            }
        }
        Long ownContractId = null;
        if (row.companySigned() && row.contractAmount != null) {
            RemarkTimeline.Entry date = signEntry != null ? signEntry : wonEntry;
            ownContractId = syncContract(opportunityId, "own", row.contractAmount, primaryChannel, date == null ? null : date.date,
                    dryRun, changes, out.getWarnings());
            if (date != null) {
                usedFor.merge(date.hash, "本方合同签署日", (a, b) -> a + "、" + b);
            }
        } else if (opportunityId != null) {
            ownContractId = singleSignedOwnContract(opportunityId);
        }

        // 5. 项目：先建/更新项目（含里程碑）。开票/到账/应收要挂的「终验里程碑」由这一步产生，
        //    必须排在「开票、到账」前面，否则应收挂不上里程碑、退回用合同签订日当到期日 → 一导入就逾期。
        syncProject(row, opportunityId, ownContractId, dryRun, changes);

        // 6. 开票、到账（按差额补登，日期记今天）
        if ((row.invoiced != null || row.received != null) && ownContractId == null && !(dryRun && row.companySigned() && row.contractAmount != null)) {
            out.getWarnings().add("有开票/收款金额但没有已签本方合同，未登记");
        } else if (row.invoiced != null || row.received != null) {
            // 经季总回款的，付款方是季总
            syncMoney(row, timeline, usedFor, out, opportunityId, ownContractId, collectionId != null ? collectionId : primaryChannel,
                    dryRun, changes, out.getWarnings());
        }

        out.setAction(existing == null ? "create" : changes.isEmpty() ? "unchanged" : "update");
        // 备注线索：真正导入时落库（与本行同一事务），已存在跳过、已采纳/已忽略保持原状态
        List<ImportClueDO> savedClues = null;
        if (!dryRun && opportunityId != null && !timeline.clues.isEmpty()) {
            savedClues = clueService.saveFromImport(opportunityId, timeline.clues);
        }
        describeTimeline(timeline, usedFor, savedClues, out);
    }

    /**
     * Excel 导入：公司签约且有已签本方合同 → 商机下没有项目就新建，有就更新；
     * 「开发模式」含「定开」标记为定开项目，「公司进展」推进项目状态（只往前推，走现有状态机）。
     */
    private void syncProject(ExcelRow row, Long opportunityId, Long ownContractId, boolean dryRun, List<String> changes) {
        if (!row.companySigned() || ownContractId == null || opportunityId == null) {
            return;
        }
        boolean needDev = StrUtil.contains(StrUtil.blankToDefault(row.devMode, ""), "定开");
        String target = com.company.sales.module.channel.service.delivery.ChannelDeliveryService.mapDevStatus(row.devStatus);
        if (dryRun) {
            List<Map<String, Object>> projects = jdbcTemplate.queryForList("SELECT status, need_dev, dev_status_text"
                    + " FROM channel_project WHERE opportunity_id=? AND tenant_id=? AND deleted=0 ORDER BY id LIMIT 1",
                    opportunityId, tenant());
            if (projects.isEmpty()) {
                changes.add("将新建项目" + (needDev ? "（定开）" : ""));
                return;
            }
            Map<String, Object> project = projects.get(0);
            boolean changed = (needDev && !Boolean.TRUE.equals(project.get("need_dev")))
                    || !StrUtil.equals(StrUtil.blankToDefault(row.devStatus, ""),
                            StrUtil.blankToDefault((String) project.get("dev_status_text"), ""))
                    || (target != null && !target.equals(project.get("status")));
            if (changed) {
                changes.add("更新项目" + (needDev ? "（定开）" : ""));
            }
            return;
        }
        Long owner = jdbcTemplate.queryForObject("SELECT owner_user_id FROM channel_opportunity"
                + " WHERE id=? AND tenant_id=? AND deleted=0", Long.class, opportunityId, tenant());
        var result = deliveryService.syncProjectFromImport(opportunityId, ownContractId, row.name(), owner,
                needDev, row.devStatus);
        if (result.created()) {
            changes.add("新建项目" + (needDev ? "（定开）" : ""));
            ImportJournal.add("create_project", "project", result.projectId(), null,
                    Map.of("name", StrUtil.blankToDefault(row.name(), "")), "新建交付项目");
        } else if (result.changed()) {
            changes.add("更新项目" + (needDev ? "（定开）" : ""));
        }
        if (!java.util.Objects.equals(result.statusFrom(), result.statusTo())) {
            changes.add("项目状态 " + PROJECT_STATUS_LABEL.getOrDefault(result.statusFrom(), result.statusFrom())
                    + " → " + PROJECT_STATUS_LABEL.getOrDefault(result.statusTo(), result.statusTo()));
        }
        // 原表标已完成/已上线，但状态机要求有通过的终验：停在验收中，提示补验收
        if ("accepted".equals(target) && !"accepted".equals(result.statusTo())) {
            changes.add("需补验收（原表标记" + row.devStatus + "，系统里还没有终验）");
        }
    }

    /** 时间线与线索写入结果（不含「暂无进展」） */
    private static void describeTimeline(RemarkTimeline.Result timeline, Map<String, String> usedFor,
                                         List<ImportClueDO> saved, ExcelImportResultVO.Row out) {
        for (RemarkTimeline.Entry entry : timeline.entries) {
            if (!entry.isEvent() && !entry.fixed) {
                continue;
            }
            ExcelImportResultVO.TimelineItem item = new ExcelImportResultVO.TimelineItem();
            item.setDate(entry.date);
            item.setDateText(entry.dateText);
            item.setKind(entry.kind);
            item.setText(entry.text);
            item.setAmount(entry.amount);
            item.setDoubtful(entry.doubtful);
            item.setDoubtReason(entry.doubtReason);
            item.setFixed(entry.fixed);
            item.setUsedFor(usedFor.get(entry.hash));
            item.setTextHash(entry.hash);
            out.getTimeline().add(item);
        }
        for (RemarkTimeline.Clue clue : timeline.clues) {
            ExcelImportResultVO.ClueItem item = new ExcelImportResultVO.ClueItem();
            item.setType(clue.type);
            item.setText(clue.text);
            item.setDate(clue.date);
            item.setValue(clue.value);
            if (saved != null) {
                for (ImportClueDO savedClue : saved) {
                    if (savedClue.getClueType().equals(clue.type) && savedClue.getClueText().equals(clue.text)) {
                        item.setId(savedClue.getId());
                        item.setStatus(savedClue.getStatus());
                        break;
                    }
                }
            }
            out.getClues().add(item);
        }
    }

    /** 人工修正：原文哈希 → [类型, 日期] */
    private Map<String, String[]> fixes(String importKey) {
        Map<String, String[]> result = new HashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT text_hash, fixed_kind, fixed_date FROM channel_import_remark_fix"
                + " WHERE tenant_id=? AND import_key=? AND deleted=0", tenant(), importKey)) {
            Object date = row.get("fixed_date");
            result.put((String) row.get("text_hash"), new String[]{(String) row.get("fixed_kind"), date == null ? null : date.toString()});
        }
        return result;
    }

    /** 保存备注解析修正（同一条再次修正时覆盖） */
    public void saveRemarkFix(com.company.sales.module.channel.controller.admin.importexcel.vo.RemarkFixReqVO request) {
        businessGuard.requirePermission("channel:opportunity:import");
        if (request.getKind() != null && !RemarkTimeline.KIND_LABEL.containsKey(request.getKind())) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "类型无效：" + request.getKind());
        }
        String actor = businessGuard.actor().toString();
        int updated = jdbcTemplate.update("UPDATE channel_import_remark_fix SET fixed_kind=?, fixed_date=?, deleted=0, updater=?"
                        + " WHERE tenant_id=? AND import_key=? AND text_hash=?", request.getKind(),
                request.getDate() == null ? null : Date.valueOf(request.getDate()), actor, tenant(), request.getImportKey(), request.getTextHash());
        if (updated == 0) {
            jdbcTemplate.update("INSERT INTO channel_import_remark_fix(import_key, text_hash, fixed_kind, fixed_date, creator, updater, tenant_id)"
                            + " VALUES(?,?,?,?,?,?,?)", request.getImportKey(), request.getTextHash(), request.getKind(),
                    request.getDate() == null ? null : Date.valueOf(request.getDate()), actor, actor, tenant());
        }
    }

    /**
     * 跟进：备注里每条有内容的（不含「暂无进展」）记一次，发生时间为备注日期 9:00；
     * 没有日期的文字、写在最后的整体说明、「最新进展」列合成一条。已存在相同时间与内容的不重复记。
     */
    private void syncFollowUps(ExcelRow row, RemarkTimeline.Result timeline, Long opportunityId, boolean dryRun, List<String> changes) {
        Map<String, LocalDateTime> wanted = new LinkedHashMap<>();
        for (RemarkTimeline.Entry entry : timeline.entries) {
            if (entry.isEvent() && StrUtil.isNotBlank(entry.text)) {
                String label = RemarkTimeline.KIND_LABEL.getOrDefault(entry.kind, "其他");
                String content = (RemarkTimeline.OTHER.equals(entry.kind) ? "" : "【" + label + "】") + entry.text;
                wanted.putIfAbsent(StrUtil.sub(content, 0, 4000), entry.date.atTime(9, 0));
            }
        }
        List<String> general = new ArrayList<>();
        if (StrUtil.isNotBlank(row.latest)) {
            general.add("最新进展：" + row.latest.trim());
        }
        if (timeline.undated != null && !timeline.undated.matches("^(暂无进展|暂无|无)$")) {
            general.add("备注：" + timeline.undated);
        }
        for (String note : timeline.notes) {
            general.add("备注：" + note);
        }
        if (!general.isEmpty()) {
            wanted.putIfAbsent(StrUtil.sub(String.join("\n", general), 0, 4000), null);
        }
        if (wanted.isEmpty()) {
            return;
        }
        java.util.Set<String> existing = opportunityId == null ? java.util.Set.of() : new java.util.HashSet<>(jdbcTemplate.queryForList(
                "SELECT content FROM channel_follow_up WHERE opportunity_id=? AND tenant_id=? AND deleted=0", String.class, opportunityId, tenant()));
        List<Map.Entry<String, LocalDateTime>> missing = wanted.entrySet().stream().filter(item -> !existing.contains(item.getKey())).toList();
        if (missing.isEmpty()) {
            return;
        }
        Map.Entry<String, LocalDateTime> newest = missing.get(0);
        changes.add("记录跟进 " + missing.size() + " 条（如：" + (newest.getValue() == null ? "" : newest.getValue().toLocalDate() + " ")
                + StrUtil.maxLength(newest.getKey().replace("\n", " "), 30) + "）");
        if (dryRun) {
            return;
        }
        // 从最早的开始记，最后跟进时间停在最近一次
        List<Map.Entry<String, LocalDateTime>> ordered = new ArrayList<>(missing);
        java.util.Collections.reverse(ordered);
        for (Map.Entry<String, LocalDateTime> item : ordered) {
            FollowUpSaveReqVO followUp = new FollowUpSaveReqVO();
            followUp.setOpportunityId(opportunityId);
            followUp.setMethod("other");
            followUp.setContent(item.getKey());
            followUp.setOccurredTime(item.getValue() != null ? item.getValue() : LocalDateTime.now().withNano(0));
            Long followUpId = followUpService.createFollowUp(followUp);
            ImportJournal.add("follow_up", "follow_up", followUpId, null, null, StrUtil.maxLength(item.getKey(), 60));
        }
    }

    /** 结算方式、回款通道：表里有值才更新，表里没写不清空（可能是手工设置的） */
    private void syncSettlement(ExcelRow row, Map<String, Object> existing, Long opportunityId, Long collectionId, String agent,
                                boolean dryRun, List<String> changes) {
        String currentMethod = (String) existing.get("settlement_method");
        Long currentCollection = existing.get("collection_party_id") == null ? null : ((Number) existing.get("collection_party_id")).longValue();
        String method = row.settlementMethod() != null ? row.settlementMethod() : currentMethod;
        Long collection = agent != null ? collectionId : currentCollection;
        boolean methodChanged = !java.util.Objects.equals(method, currentMethod);
        boolean collectionChanged = agent != null && (collectionId == null || !collectionId.equals(currentCollection));
        if (!methodChanged && !collectionChanged) {
            return;
        }
        List<String> parts = new ArrayList<>();
        if (methodChanged) {
            parts.add("结算方式 " + SETTLEMENT_LABEL.getOrDefault(currentMethod, "空") + " → " + SETTLEMENT_LABEL.getOrDefault(method, "空"));
        }
        if (collectionChanged) {
            parts.add("回款通道设为" + agent);
        }
        changes.add(String.join("，", parts));
        if (!dryRun) {
            com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySettlementReqVO request =
                    new com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySettlementReqVO();
            request.setId(opportunityId);
            request.setLockVersion(lockVersion(opportunityId));
            request.setSettlementMethod(method);
            request.setCollectionPartyId(collection);
            opportunityService.updateSettlement(request);
            ImportJournal.add("settlement", "opportunity", opportunityId, nullable("settlementMethod", currentMethod, "collectionPartyId", currentCollection),
                    nullable("settlementMethod", method, "collectionPartyId", collection), String.join("，", parts));
        }
    }

    static final Map<String, String> SETTLEMENT_LABEL = toLabelMap("bidding", "招投标", "cloud", "云公司", "selection", "甄选");

    /** 建一个允许 null key 的标签 Map（见 STAGE_LABEL 的注释） */
    private static Map<String, String> toLabelMap(String... pairs) {
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            map.put(pairs[i], pairs[i + 1]);
        }
        return java.util.Collections.unmodifiableMap(map);
    }

    /** @return 本次是否改成了赢单 */
    private boolean syncStage(ExcelRow row, Long opportunityId, String current, LocalDate wonDate, boolean dryRun,
                              List<String> changes, List<String> warnings) {
        if (row.voided()) {
            if ("won".equals(current)) {
                warnings.add("表中为作废，但系统中已赢单，未改动");
            } else if (!"lost".equals(current)) {
                changes.add("阶段 " + STAGE_LABEL.get(current) + " → 丢单（表中作废）");
                if (!dryRun) {
                    journalStage(opportunityId, current, "lost");
                    changeStage(opportunityId, "lost", "Excel 标记为作废");
                }
            }
            return false;
        }
        String target = row.targetStage();
        if ("lost".equals(current)) {
            warnings.add("系统中已丢单，表中为「" + StrUtil.nullToDefault(row.status, "-") + "」，未自动重新打开");
            return false;
        }
        int from = STAGE_ORDER.indexOf(current);
        int to = STAGE_ORDER.indexOf(target);
        if (to < from) {
            warnings.add("系统阶段「" + STAGE_LABEL.get(current) + "」比表中「" + STAGE_LABEL.get(target) + "」更靠后，未回退");
            return false;
        }
        if (to == from) {
            return false;
        }
        boolean won = "won".equals(target);
        changes.add("阶段 " + STAGE_LABEL.get(current) + " → " + STAGE_LABEL.get(target)
                + (won && wonDate != null ? "（赢单时间取备注 " + wonDate + "）" : ""));
        if (dryRun) {
            return won;
        }
        journalStage(opportunityId, current, target);
        if (won) {
            if (!"negotiation".equals(current)) {
                changeStage(opportunityId, "negotiation", REASON);
            }
            changeStage(opportunityId, "won", REASON + "（电信签约）");
            if (wonDate != null) {
                jdbcTemplate.update("UPDATE channel_opportunity SET closed_time=? WHERE id=? AND tenant_id=?",
                        java.sql.Timestamp.valueOf(wonDate.atTime(9, 0)), opportunityId, tenant());
            }
        } else {
            changeStage(opportunityId, target, REASON);
        }
        return won;
    }

    /** 记下改阶段前的阶段与关闭时间，撤回时恢复 */
    private void journalStage(Long opportunityId, String from, String to) {
        Map<String, Object> current = jdbcTemplate.queryForMap("SELECT closed_time, close_reason FROM channel_opportunity WHERE id=? AND tenant_id=?",
                opportunityId, tenant());
        Map<String, Object> before = new HashMap<>();
        before.put("stage", from);
        Object closed = current.get("closed_time");
        LocalDateTime closedTime = closed instanceof java.sql.Timestamp timestamp ? timestamp.toLocalDateTime()
                : closed instanceof LocalDateTime time ? time : null;
        before.put("closedTime", closedTime == null ? null : closedTime.withNano(0).toString().replace('T', ' ')
                + (closedTime.getSecond() == 0 ? ":00" : ""));
        before.put("closeReason", current.get("close_reason"));
        ImportJournal.add("stage", "opportunity", opportunityId, before, Map.of("stage", to),
                "阶段 " + STAGE_LABEL.get(from) + " → " + STAGE_LABEL.get(to));
    }

    private static Map<String, Object> nullable(Object... pairs) {
        Map<String, Object> map = new HashMap<>();
        for (int index = 0; index + 1 < pairs.length; index += 2) {
            Object value = pairs[index + 1];
            map.put((String) pairs[index], value instanceof BigDecimal decimal ? decimal.toPlainString() : value);
        }
        return map;
    }

    private void changeStage(Long opportunityId, String stage, String reason) {
        ChannelStatusReqVO request = new ChannelStatusReqVO();
        request.setId(opportunityId);
        request.setLockVersion(lockVersion(opportunityId));
        request.setStatus(stage);
        request.setReason(reason);
        // 二期：丢单必须带主因分类；Excel 导入的作废/缺失统一归到「其他」
        if ("lost".equals(stage)) {
            request.setLostReasonCode("other");
        }
        opportunityService.changeStage(request);
    }

    /**
     * 合同：导入的历史合同直接记为已签署（无签署凭证，时间线注明）。已导入的合同金额随表更新；
     * 手工录入的合同不改动，金额不一致时只提示。
     */
    private Long syncContract(Long opportunityId, String kind, BigDecimal amount, Long channelPartyId, LocalDate signedDate, boolean dryRun,
                              List<String> changes, List<String> warnings) {
        String label = "own".equals(kind) ? "本方合同" : "电信与客户合同";
        List<Map<String, Object>> contracts = opportunityId == null ? List.of() : jdbcTemplate.queryForList(
                "SELECT c.id, c.code, c.status, c.signed_date, c.remark, " + EFFECTIVE_AMOUNT + " AS amount FROM channel_contract c WHERE c.opportunity_id=?"
                        + " AND c.tenant_id=? AND c.deleted=0 AND c.kind=? AND c.status<>'void' ORDER BY c.id", opportunityId, tenant(), kind);
        Map<String, Object> imported = contracts.stream().filter(c -> String.valueOf(c.get("code")).startsWith("XLS-"))
                .findFirst().orElse(null);
        if (imported == null && !contracts.isEmpty()) {
            Map<String, Object> manual = contracts.get(0);
            BigDecimal current = (BigDecimal) manual.get("amount");
            if (contracts.size() == 1 && !same(current, amount)) {
                warnings.add(label + "为手工录入（" + money(current) + "），与表中 " + money(amount) + " 不一致，未改动");
            }
            return "own".equals(kind) && contracts.size() == 1 && Set.of("signed", "terminated").contains(manual.get("status"))
                    ? ((Number) manual.get("id")).longValue() : null;
        }
        if (imported == null) {
            changes.add("新建" + label + "（已签）" + money(amount) + (signedDate == null ? "，签署日期原表未记录" : "，签署日期取备注 " + signedDate));
            if (dryRun) {
                return null;
            }
            String actor = businessGuard.actor().toString();
            String code = "XLS-" + ("own".equals(kind) ? "O" : "U") + "-" + opportunityId;
            jdbcTemplate.update("INSERT INTO channel_contract(opportunity_id, code, name, kind, settlement_channel_party_id, owner_user_id,"
                            + " status, amount, currency, signed_date, remark, lock_version, creator, updater, tenant_id)"
                            + " VALUES(?,?,?,?,?,?,'signed',?,'CNY',?,?,0,?,?,?)",
                    opportunityId, code, label + "（Excel 导入）", kind, channelPartyId, businessGuard.actor(), amount,
                    Date.valueOf(signedDate == null ? LocalDate.now() : signedDate),
                    signedDate == null ? "Excel 导入的历史合同，无签署凭证，签署日期记为导入当天" : "Excel 导入的历史合同，无签署凭证，签署日期取自备注",
                    actor, actor, tenant());
            Long id = jdbcTemplate.queryForObject("SELECT id FROM channel_contract WHERE tenant_id=? AND code=? AND deleted=0",
                    Long.class, tenant(), code);
            businessGuard.record(opportunityId, "contract", id, "import", null, Map.of("kind", kind, "amount", amount, "status", "signed"),
                    "Excel 导入" + label + "（无签署凭证）");
            ImportJournal.add("create_contract", "contract", id, null, Map.of("amount", amount.toPlainString()), "新建" + label);
            return id;
        }
        Long id = ((Number) imported.get("id")).longValue();
        // 之前按导入当天记的签署日期，备注里找到了真实日期就更正
        if (signedDate != null && String.valueOf(imported.get("remark")).contains("导入当天")
                && !signedDate.equals(((Date) imported.get("signed_date")).toLocalDate())) {
            changes.add(label + "签署日期更正为 " + signedDate + "（取自备注）");
            if (!dryRun) {
                ImportJournal.add("contract_date", "contract", id,
                        nullable("signedDate", imported.get("signed_date").toString(), "remark", imported.get("remark")),
                        Map.of("signedDate", signedDate.toString()), label + "签署日期");
                jdbcTemplate.update("UPDATE channel_contract SET signed_date=?, remark=?, updater=? WHERE id=? AND tenant_id=?",
                        Date.valueOf(signedDate), "Excel 导入的历史合同，无签署凭证，签署日期取自备注", businessGuard.actor().toString(), id, tenant());
            }
        }
        BigDecimal current = (BigDecimal) imported.get("amount");
        if (!same(current, amount)) {
            BigDecimal planned = "own".equals(kind) ? businessGuard.planned(id) : BigDecimal.ZERO;
            if (planned.compareTo(amount) > 0) {
                warnings.add(label + "金额改为 " + money(amount) + " 会小于已排应收 " + money(planned) + "，未改动");
            } else {
                changes.add(label + "金额 " + money(current) + " → " + money(amount));
                if (!dryRun) {
                    jdbcTemplate.update("UPDATE channel_contract SET amount=?, lock_version=lock_version+1, updater=? WHERE id=? AND tenant_id=?",
                            amount, businessGuard.actor().toString(), id, tenant());
                    // 只有一期「Excel 导入」全款计划时，计划金额随合同金额同步
                    List<Map<String, Object>> plans = jdbcTemplate.queryForList("SELECT id, name FROM channel_receivable_plan"
                            + " WHERE contract_id=? AND tenant_id=? AND deleted=0 AND status='active'", id, tenant());
                    Object syncedPlan = null;
                    if (plans.size() == 1 && String.valueOf(plans.get(0).get("name")).contains("Excel 导入")) {
                        syncedPlan = plans.get(0).get("id");
                        jdbcTemplate.update("UPDATE channel_receivable_plan SET amount=?, lock_version=lock_version+1 WHERE id=? AND tenant_id=?",
                                amount, syncedPlan, tenant());
                    }
                    ImportJournal.add("contract_amount", "contract", id, nullable("amount", current, "planId", syncedPlan),
                            Map.of("amount", amount.toPlainString()), label + "金额");
                    businessGuard.record(opportunityId, "contract", id, "import_update", Map.of("amount", current), Map.of("amount", amount),
                            "Excel 同步" + label + "金额");
                }
            }
        }
        return id;
    }

    private void syncMoney(ExcelRow row, RemarkTimeline.Result timeline, Map<String, String> usedFor, ExcelImportResultVO.Row out,
                           Long opportunityId, Long contractId, Long payerPartyId, boolean dryRun,
                           List<String> changes, List<String> warnings) {
        RemarkTimeline.Entry invoiceEntry = timeline.latest(RemarkTimeline.INVOICE);
        RemarkTimeline.Entry receiptEntry = timeline.latest(RemarkTimeline.RECEIPT);
        BigDecimal invoicedNow = contractId == null ? BigDecimal.ZERO : jdbcTemplate.queryForObject(
                "SELECT " + CONTRACT_INVOICED + " FROM channel_contract c WHERE c.id=? AND c.tenant_id=?", BigDecimal.class, contractId, tenant());
        BigDecimal receivedNow = contractId == null ? BigDecimal.ZERO : jdbcTemplate.queryForObject(
                "SELECT " + CONTRACT_RECEIVED + " FROM channel_contract c WHERE c.id=? AND c.tenant_id=?", BigDecimal.class, contractId, tenant());
        BigDecimal contractAmount = contractId != null ? jdbcTemplate.queryForObject("SELECT " + EFFECTIVE_AMOUNT
                + " FROM channel_contract c WHERE c.id=? AND c.tenant_id=?", BigDecimal.class, contractId, tenant()) : row.contractAmount;
        BigDecimal invoiceDelta = row.invoiced == null ? BigDecimal.ZERO : row.invoiced.subtract(invoicedNow);
        BigDecimal receiptDelta = row.received == null ? BigDecimal.ZERO : row.received.subtract(receivedNow);
        // 合同额常少写小数尾数（万元只写 2 位）；实际开票/收款略超时，把合同额抬到实际值（修正尾差），
        // 使应收计划与发票额度校验通过。规则仍严格要求「应收 ≤ 合同额」。
        if (contractId != null && contractAmount != null) {
            BigDecimal raised = contractAmount;
            if (row.invoiced != null && row.invoiced.compareTo(raised) > 0) {
                raised = row.invoiced;
            }
            if (row.received != null && row.received.compareTo(raised) > 0) {
                raised = row.received;
            }
            if (raised.compareTo(contractAmount) > 0) {
                if (!dryRun) {
                    jdbcTemplate.update("UPDATE channel_contract SET amount=?, lock_version=lock_version+1, updater=?"
                            + " WHERE id=? AND tenant_id=?", raised, businessGuard.actor().toString(), contractId, tenant());
                }
                changes.add("合同额 " + money(contractAmount) + " → " + money(raised) + "（原表少写小数尾数，按实际开票/收款修正）");
                contractAmount = raised;
            }
        }
        BigDecimal planFloor = contractAmount;
        if (row.invoiced != null && row.invoiced.compareTo(invoicedNow) < 0) {
            warnings.add("系统已开票 " + money(invoicedNow) + " 多于表中 " + money(row.invoiced) + "，未改动");
        }
        if (row.received != null && row.received.compareTo(receivedNow) < 0) {
            warnings.add("系统已收 " + money(receivedNow) + " 多于表中 " + money(row.received) + "，未改动");
        }
        if (invoiceDelta.signum() > 0) {
            changes.add("补登已开票 " + money(invoiceDelta) + "（发票号" + IMPORTED_INVOICE_NO + "，"
                    + (invoiceEntry == null ? "日期未知，记为导入当天" : "开票日期取备注 " + invoiceEntry.date) + "）");
            if (invoiceEntry == null) {
                out.setUnknownDates(out.getUnknownDates() + 1);
            } else {
                usedFor.merge(invoiceEntry.hash, "开票日期", (a, b) -> a + "、" + b);
            }
        }
        if (receiptDelta.signum() > 0) {
            changes.add("补登已到账并核销 " + money(receiptDelta) + "（"
                    + (receiptEntry == null ? "日期未知，记为导入当天" : "到账日期取备注 " + receiptEntry.date) + "）");
            if (receiptEntry == null) {
                out.setUnknownDates(out.getUnknownDates() + 1);
            } else {
                usedFor.merge(receiptEntry.hash, "到账日期", (a, b) -> a + "、" + b);
            }
        }
        if (dryRun || (invoiceDelta.signum() <= 0 && receiptDelta.signum() <= 0)) {
            return;
        }
        Long planId = importPlan(contractId, payerPartyId, planFloor);
        String stamp = LocalDate.now().toString().replace("-", "");
        if (invoiceDelta.signum() > 0) {
            InvoiceSaveReqVO invoice = new InvoiceSaveReqVO();
            invoice.setReceivablePlanId(planId);
            invoice.setRequestKey("xls-inv-" + contractId + "-" + row.invoiced.toPlainString());
            invoice.setInvoiceType("normal");
            invoice.setAmount(invoiceDelta);
            invoice.setOwnerUserId(businessGuard.actor());
            invoice.setRemark(invoiceEntry == null ? "Excel 导入：开票日期与发票号原表未记录"
                    : "Excel 导入：发票号原表未记录，开票日期取自备注「" + StrUtil.maxLength(invoiceEntry.text, 60) + "」");
            Long invoiceId = invoiceService.saveDraft(invoice);
            InvoiceIssueReqVO issue = new InvoiceIssueReqVO();
            issue.setId(invoiceId);
            issue.setLockVersion(jdbcTemplate.queryForObject("SELECT lock_version FROM channel_invoice WHERE id=?", Integer.class, invoiceId));
            issue.setInvoiceNo(IMPORTED_INVOICE_NO);
            issue.setIssuedDate(invoiceEntry == null ? LocalDate.now() : invoiceEntry.date);
            invoiceService.issue(issue);
            ImportJournal.add("invoice", "invoice", invoiceId, null, Map.of("amount", invoiceDelta.toPlainString()), "补登已开票");
        }
        if (receiptDelta.signum() > 0) {
            if (payerPartyId == null) {
                warnings.add("没有归属渠道，无法确定付款方，未登记到账");
                return;
            }
            ReceiptSaveReqVO receipt = new ReceiptSaveReqVO();
            receipt.setOpportunityId(opportunityId);
            receipt.setCode("XLS-R-" + contractId + "-" + stamp + "-" + receiptDelta.toPlainString().replace(".", ""));
            receipt.setRequestKey("xls-rcv-" + contractId + "-" + row.received.toPlainString());
            receipt.setPayerPartyId(payerPartyId);
            receipt.setAmount(receiptDelta);
            receipt.setCurrency("CNY");
            receipt.setReceivedTime((receiptEntry == null ? LocalDate.now() : receiptEntry.date).atStartOfDay());
            receipt.setRemark(receiptEntry == null ? "Excel 导入：到账日期原表未记录"
                    : "Excel 导入：到账日期取自备注「" + StrUtil.maxLength(receiptEntry.text, 60) + "」");
            receipt.setStatus("draft");
            Long receiptId = receiptService.createReceipt(receipt);
            receiptService.confirmReceipt(receiptId, jdbcTemplate.queryForObject("SELECT lock_version FROM channel_receipt WHERE id=?",
                    Integer.class, receiptId));
            ReceiptAllocationSaveReqVO allocation = new ReceiptAllocationSaveReqVO();
            allocation.setReceiptId(receiptId);
            allocation.setReceivablePlanId(planId);
            allocation.setAmount(receiptDelta);
            allocation.setRequestKey("xls-alloc-" + receiptId);
            allocationService.allocate(allocation);
            ImportJournal.add("receipt", "receipt", receiptId, null, Map.of("amount", receiptDelta.toPlainString()), "补登已到账并核销");
        }
    }

    /** 导入用的应收计划：合同没有计划时建一期全款（里程碑触发、无到期日，不会算逾期） */
    private Long importPlan(Long contractId, Long payerPartyId, BigDecimal minAmount) {
        List<Long> plans = jdbcTemplate.queryForList("SELECT id FROM channel_receivable_plan WHERE contract_id=? AND tenant_id=?"
                + " AND deleted=0 AND status='active' ORDER BY installment_no, id", Long.class, contractId, tenant());
        if (!plans.isEmpty()) {
            // 计划已存在：实际开票/收款超出计划额时抬到实际值，避免发票超额度而失败
            Long planId = plans.get(0);
            if (minAmount != null) {
                BigDecimal planAmount = jdbcTemplate.queryForObject("SELECT amount FROM channel_receivable_plan WHERE id=? AND tenant_id=?",
                        BigDecimal.class, planId, tenant());
                if (planAmount != null && minAmount.compareTo(planAmount) > 0) {
                    jdbcTemplate.update("UPDATE channel_receivable_plan SET amount=?, updater=? WHERE id=? AND tenant_id=?",
                            minAmount, businessGuard.actor().toString(), planId, tenant());
                    ImportJournal.add("update_plan", "receivable_plan", planId, Map.of("amount", planAmount.toPlainString()),
                            Map.of("amount", minAmount.toPlainString()), "应收计划抬到实际开票/收款金额");
                }
            }
            return planId;
        }
        BigDecimal amount = jdbcTemplate.queryForObject("SELECT " + EFFECTIVE_AMOUNT + " FROM channel_contract c WHERE c.id=? AND c.tenant_id=?",
                BigDecimal.class, contractId, tenant());
        if (minAmount != null && minAmount.compareTo(amount) > 0) {
            amount = minAmount;
        }
        ReceivablePlanSaveReqVO plan = new ReceivablePlanSaveReqVO();
        plan.setContractId(contractId);
        plan.setInstallmentNo(1);
        plan.setName("全款（Excel 导入，原表无分期）");
        plan.setPayerPartyId(payerPartyId);
        plan.setAmount(amount);
        plan.setCurrency("CNY");
        plan.setStatus("active");
        plan.setOwnerUserId(businessGuard.actor());
        // 触发依据现在只有 date/signing/milestone，而 milestone 必须挂到一个里程碑上
        // （见 ChannelBusinessGuard.acceptance）。导入的「全款」没有分期信息，统一挂到项目的终验里程碑，
        // 语义上等于「验收后付款」；项目还没有里程碑时退回按日期，至少保证能建出来。
        Long acceptanceId = finalMilestoneId(contractId);
        if (acceptanceId != null) {
            plan.setTriggerType("milestone");
            plan.setAcceptanceId(acceptanceId);
            plan.setTriggerDescription("Excel 导入，挂到终验；按实际约定补录分期与到期日");
        } else {
            plan.setTriggerType("date");
            plan.setDueDate(signedDateOf(contractId));
            plan.setTriggerDescription("Excel 导入，按实际约定补录分期与到期日");
        }
        Long planId = receivablePlanService.createReceivablePlan(plan);
        ImportJournal.add("create_plan", "receivable_plan", planId, null, Map.of("amount", amount.toPlainString()), "新建应收计划（全款）");
        return planId;
    }

    /** 本方合同所属项目的终验里程碑编号（导入的应收挂到它）；项目还没有里程碑时返回 null */
    private Long finalMilestoneId(Long contractId) {
        List<Long> ids = jdbcTemplate.queryForList("SELECT a.id FROM channel_acceptance a"
                        + " JOIN channel_project p ON p.id=a.project_id AND p.tenant_id=a.tenant_id"
                        + " WHERE p.own_contract_id=? AND p.tenant_id=? AND p.deleted=0"
                        + " AND a.deleted=0 AND a.kind='final' ORDER BY a.sort_no, a.id LIMIT 1",
                Long.class, contractId, tenant());
        return ids.isEmpty() ? null : ids.get(0);
    }

    /** 合同签订日；没有就取今天 */
    private LocalDate signedDateOf(Long contractId) {
        LocalDate signed = jdbcTemplate.queryForObject("SELECT signed_date FROM channel_contract WHERE id=? AND tenant_id=?",
                LocalDate.class, contractId, tenant());
        return signed == null ? LocalDate.now() : signed;
    }

    // ============================== 辅助 ==============================

    private Map<String, Object> findByKey(String key) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT id, stage, cost_price, agreed_price, settlement_method, collection_party_id, retained_profit FROM channel_opportunity"
                + " WHERE tenant_id=? AND import_key=? AND deleted=0", tenant(), key);
        return rows.isEmpty() ? null : rows.get(0);
    }

    /** 按名称精确匹配主体，没有则新建（同一次导入只在第一次出现时提示） */
    private Long party(String name, boolean dryRun, List<String> changes, Context context) {
        List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM channel_party WHERE tenant_id=? AND deleted=0 AND name=? ORDER BY id LIMIT 1",
                Long.class, tenant(), name.trim());
        if (!ids.isEmpty()) {
            return ids.get(0);
        }
        similar(name.trim(), context);
        if (context.announced.add(name.trim())) {
            changes.add("新建主体「" + name.trim() + "」");
        }
        if (dryRun) {
            return null;
        }
        PartySaveReqVO request = new PartySaveReqVO();
        request.setCode("PTY-XLS-" + SecureUtil.md5(name.trim()).substring(0, 10).toUpperCase(Locale.ROOT));
        request.setName(StrUtil.sub(name.trim(), 0, 200));
        request.setKind("organization");
        request.setOwnerUserId(businessGuard.actor());
        request.setStatus(0);
        request.setRemark("Excel 导入");
        Long partyId = partyService.createParty(request);
        ImportJournal.add("create_party", "party", partyId, null, Map.of("name", name.trim()), "新建主体「" + name.trim() + "」");
        return partyId;
    }

    /** 新名称与已有主体疑似同一个（互相包含或只差一两个字）时提示，确认后记为别名 */
    private void similar(String name, Context context) {
        if (context.out == null || !context.similarReported.add(name)) {
            return;
        }
        String target = norm(name);
        List<String> candidates = new ArrayList<>();
        for (Map<String, Object> party : context.parties) {
            String candidate = (String) party.get("name");
            String other = norm(candidate);
            if (other.equals(target) || other.length() < 2 || target.length() < 2) {
                continue;
            }
            boolean contains = other.contains(target) || target.contains(other);
            // 只差一两个字：4～7 个字允许差 1 个，8 个字以上允许差 2 个（避免「太仓电信」「苏州电信」这类被当成同一个）
            int shorter = Math.min(other.length(), target.length());
            boolean close = shorter >= 4 && distance(other, target) <= (shorter >= 8 ? 2 : 1);
            if (contains || close) {
                candidates.add(candidate);
            }
            if (candidates.size() >= 3) {
                break;
            }
        }
        for (String candidate : candidates) {
            ExcelImportResultVO.Issue issue = new ExcelImportResultVO.Issue();
            issue.setLevel("info");
            issue.setCode("similar_name");
            issue.setAlias(name);
            issue.setCandidate(candidate);
            issue.setMessage("「" + name + "」与已有的「" + candidate + "」疑似同一个，确认后合并，不再新建");
            context.out.getIssues().add(issue);
        }
    }

    /** 编辑距离 */
    static int distance(String a, String b) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[b.length()];
    }

    private void link(Long opportunityId, Long partyId, String role) {
        OpportunityPartySaveReqVO link = new OpportunityPartySaveReqVO();
        link.setOpportunityId(opportunityId);
        link.setPartyId(partyId);
        link.setRole(role);
        link.setLockVersion(lockVersion(opportunityId));
        associationService.linkParty(link);
    }

    private boolean followUpExists(Long opportunityId, String content) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_follow_up WHERE opportunity_id=? AND tenant_id=?"
                + " AND deleted=0 AND content=?", Integer.class, opportunityId, tenant(), content);
        return count != null && count > 0;
    }

    private Long singleSignedOwnContract(Long opportunityId) {
        List<Long> ids = jdbcTemplate.queryForList("SELECT c.id FROM channel_contract c WHERE c.opportunity_id=? AND c.tenant_id=?"
                + " AND c.deleted=0 AND c.kind='own' AND " + SIGNED, Long.class, opportunityId, tenant());
        return ids.size() == 1 ? ids.get(0) : null;
    }

    private Integer lockVersion(Long opportunityId) {
        return jdbcTemplate.queryForObject("SELECT lock_version FROM channel_opportunity WHERE id=? AND tenant_id=?",
                Integer.class, opportunityId, tenant());
    }

    private static boolean same(BigDecimal a, BigDecimal b) {
        return a == null ? b == null : b != null && a.compareTo(b) == 0;
    }

    private static String money(BigDecimal value) {
        if (value == null) {
            return "空";
        }
        return value.abs().compareTo(WAN) >= 0
                ? value.divide(WAN, 4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + " 万"
                : value.stripTrailingZeros().toPlainString() + " 元";
    }

    private static Long tenant() {
        return ChannelTenantContext.tenantId();
    }
}
