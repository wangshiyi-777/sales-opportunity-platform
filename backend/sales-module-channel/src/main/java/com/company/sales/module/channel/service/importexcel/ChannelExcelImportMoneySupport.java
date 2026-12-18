package com.company.sales.module.channel.service.importexcel;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.importexcel.vo.ExcelImportResultVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceIssueReqVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceSaveReqVO;
import com.company.sales.module.channel.controller.admin.receipt.vo.ReceiptSaveReqVO;
import com.company.sales.module.channel.controller.admin.receiptallocation.vo.ReceiptAllocationSaveReqVO;
import com.company.sales.module.channel.controller.admin.receivableplan.vo.ReceivablePlanSaveReqVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.invoice.ChannelInvoiceService;
import com.company.sales.module.channel.service.receipt.ReceiptService;
import com.company.sales.module.channel.service.receiptallocation.ReceiptAllocationService;
import com.company.sales.module.channel.service.receivableplan.ReceivablePlanService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.company.sales.module.channel.service.amount.ChannelAmountSql.*;

/**
 * {@link ChannelExcelImportService} 的合同 / 开票 / 到账写入辅助：把一行 Excel 的金额落成本方与电信合同、
 * 补登开票与到账、维护导入用的应收计划。抽出来仅为让主类瘦身，SQL 文本、权限、事务边界与其原本完全一致；
 * 事务仍由主类 {@code apply} 所在的行级事务模板统一包裹。
 */
@Component
public class ChannelExcelImportMoneySupport {

    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private ChannelInvoiceService invoiceService;
    @Resource private ReceiptService receiptService;
    @Resource private ReceiptAllocationService allocationService;
    @Resource private ReceivablePlanService receivablePlanService;

    /**
     * 合同：导入的历史合同直接记为已签署（无签署凭证，时间线注明）。已导入的合同金额随表更新；
     * 手工录入的合同不改动，金额不一致时只提示。
     */
    Long syncContract(Long opportunityId, String kind, BigDecimal amount, Long channelPartyId, LocalDate signedDate, boolean dryRun,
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
            if (contracts.size() == 1 && !ChannelExcelImportSupport.same(current, amount)) {
                warnings.add(label + "为手工录入（" + ChannelExcelImportSupport.money(current) + "），与表中 " + ChannelExcelImportSupport.money(amount) + " 不一致，未改动");
            }
            return "own".equals(kind) && contracts.size() == 1 && Set.of("signed", "terminated").contains(manual.get("status"))
                    ? ((Number) manual.get("id")).longValue() : null;
        }
        if (imported == null) {
            changes.add("新建" + label + "（已签）" + ChannelExcelImportSupport.money(amount) + (signedDate == null ? "，签署日期原表未记录" : "，签署日期取备注 " + signedDate));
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
                        ChannelExcelImportSupport.nullable("signedDate", imported.get("signed_date").toString(), "remark", imported.get("remark")),
                        Map.of("signedDate", signedDate.toString()), label + "签署日期");
                jdbcTemplate.update("UPDATE channel_contract SET signed_date=?, remark=?, updater=? WHERE id=? AND tenant_id=?",
                        Date.valueOf(signedDate), "Excel 导入的历史合同，无签署凭证，签署日期取自备注", businessGuard.actor().toString(), id, tenant());
            }
        }
        BigDecimal current = (BigDecimal) imported.get("amount");
        if (!ChannelExcelImportSupport.same(current, amount)) {
            BigDecimal planned = "own".equals(kind) ? businessGuard.planned(id) : BigDecimal.ZERO;
            if (planned.compareTo(amount) > 0) {
                warnings.add(label + "金额改为 " + ChannelExcelImportSupport.money(amount) + " 会小于已排应收 " + ChannelExcelImportSupport.money(planned) + "，未改动");
            } else {
                changes.add(label + "金额 " + ChannelExcelImportSupport.money(current) + " → " + ChannelExcelImportSupport.money(amount));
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
                    ImportJournal.add("contract_amount", "contract", id, ChannelExcelImportSupport.nullable("amount", current, "planId", syncedPlan),
                            Map.of("amount", amount.toPlainString()), label + "金额");
                    businessGuard.record(opportunityId, "contract", id, "import_update", Map.of("amount", current), Map.of("amount", amount),
                            "Excel 同步" + label + "金额");
                }
            }
        }
        return id;
    }

    void syncMoney(ChannelExcelImportService.ExcelRow row, RemarkTimeline.Result timeline, Map<String, String> usedFor, ExcelImportResultVO.Row out,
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
                changes.add("合同额 " + ChannelExcelImportSupport.money(contractAmount) + " → " + ChannelExcelImportSupport.money(raised) + "（原表少写小数尾数，按实际开票/收款修正）");
                contractAmount = raised;
            }
        }
        BigDecimal planFloor = contractAmount;
        if (row.invoiced != null && row.invoiced.compareTo(invoicedNow) < 0) {
            warnings.add("系统已开票 " + ChannelExcelImportSupport.money(invoicedNow) + " 多于表中 " + ChannelExcelImportSupport.money(row.invoiced) + "，未改动");
        }
        if (row.received != null && row.received.compareTo(receivedNow) < 0) {
            warnings.add("系统已收 " + ChannelExcelImportSupport.money(receivedNow) + " 多于表中 " + ChannelExcelImportSupport.money(row.received) + "，未改动");
        }
        if (invoiceDelta.signum() > 0) {
            // R2-10：原表没记开票日的，开票日期留空（不用导入当天冒充），前端显示「原表未记录」。
            changes.add("补登已开票 " + ChannelExcelImportSupport.money(invoiceDelta) + "（发票号" + ChannelExcelImportService.IMPORTED_INVOICE_NO + "，"
                    + (invoiceEntry == null ? "开票日期原表未记录" : "开票日期取备注 " + invoiceEntry.date) + "）");
            if (invoiceEntry == null) {
                out.setUnknownDates(out.getUnknownDates() + 1);
            } else {
                usedFor.merge(invoiceEntry.hash, "开票日期", (a, b) -> a + "、" + b);
            }
        }
        if (receiptDelta.signum() > 0) {
            changes.add("补登已到账并核销 " + ChannelExcelImportSupport.money(receiptDelta) + "（"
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
            issue.setInvoiceNo(ChannelExcelImportService.IMPORTED_INVOICE_NO);
            // R2-10：只有真从备注识别出开票日才填，否则留空（前端显示「原表未记录」）
            issue.setIssuedDate(invoiceEntry == null ? null : invoiceEntry.date);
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

    private static Long tenant() {
        return ChannelTenantContext.tenantId();
    }
}
