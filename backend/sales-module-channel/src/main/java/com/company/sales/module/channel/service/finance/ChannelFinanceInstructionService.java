package com.company.sales.module.channel.service.finance;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceIssueReqVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceSaveReqVO;
import com.company.sales.module.channel.controller.admin.receipt.vo.ReceiptSaveReqVO;
import com.company.sales.module.channel.controller.admin.receiptallocation.vo.ReceiptAllocationSaveReqVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.amount.ChannelAmountSql;
import com.company.sales.module.channel.service.invoice.ChannelInvoiceService;
import com.company.sales.module.channel.service.receipt.ReceiptServiceImpl;
import com.company.sales.module.channel.service.receiptallocation.ReceiptAllocationServiceImpl;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.CONTRACT_RECEIVED;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.EFFECTIVE_AMOUNT;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.PLAN_SETTLED;

/**
 * 财务「待开票 / 待查账」极简指令池（二期 §2.5）。
 *
 * <p>设计要点：这里<b>不写任何账</b>，只做指令流转。
 * 「确认已到账」和「已开出并回传」都在同一个事务里调用一期既有的
 * 到账 / 核销 / 开票服务，自动继承现金池解锁、催收承诺兑现、并发锁等既有行为。
 */
@Service
public class ChannelFinanceInstructionService {

    private static final org.slf4j.Logger LOG =
            org.slf4j.LoggerFactory.getLogger(ChannelFinanceInstructionService.class);

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ReceiptServiceImpl receiptService;
    @Resource
    private ReceiptAllocationServiceImpl allocationService;
    @Resource
    private ChannelInvoiceService invoiceService;
    @Resource
    private ChannelReceivableDeductionService deductionService;
    /** 四期：手续费平账要独立事务，避免失败把到账核销一起回滚 */
    @Resource
    private org.springframework.transaction.PlatformTransactionManager transactionManager;

    /** 发起指令（商务 / PM / 总控） */
    @Transactional(rollbackFor = Exception.class)
    public Long create(Request request) {
        businessGuard.requirePermission("channel:finance:instruction:create");
        businessGuard.lockOpportunityForFinance(request.opportunityId());
        if (!"issue_invoice".equals(request.instructionType()) && !"check_receipt".equals(request.instructionType())) {
            throw new com.company.sales.framework.common.exception.ServiceException(INVALID_CONFIGURATION.getCode(), "指令类型只能是通知开票或请查到账");
        }
        businessGuard.amount(request.requestedAmount(), true);
        requireOwnSignedContract(request.contractId(), request.opportunityId());
        // 四期（D-9）：附件要过归属/大小校验；期次必须属于这份合同；
        // request_key 不能为空（NULL 不受唯一键约束，重复提交就会生成重复指令）。
        if (StrUtil.isNotBlank(request.requesterFileIds())) {
            businessGuard.attachments(request.requesterFileIds());
        }
        if (request.receivablePlanId() != null) {
            Integer matched = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM channel_receivable_plan WHERE id=? AND contract_id=? AND tenant_id=? AND deleted=0",
                    Integer.class, request.receivablePlanId(), request.contractId(), ChannelTenantContext.tenantId());
            if (matched == null || matched == 0) {
                throw new ServiceException(INVALID_REFERENCE.getCode(), "所选期次不属于这份合同");
            }
        }
        String requestKey = StrUtil.isNotBlank(request.requestKey())
                ? request.requestKey()
                : "fin-ins-" + java.util.UUID.randomUUID();
        String actor = String.valueOf(businessGuard.actor());
        Long id = com.company.sales.module.channel.util.ChannelJdbc.insertReturningId(jdbcTemplate,
                "INSERT INTO channel_finance_instruction(instruction_type, opportunity_id, contract_id,"
                        + " receivable_plan_id, requester_user_id, requested_amount, invoice_type, tax_rate,"
                        + " buyer_snapshot_json, requester_note, requester_file_ids, status, request_key,"
                        + " creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?,?,?,?,'pending',?,?,?,?)",
                request.instructionType(), request.opportunityId(), request.contractId(), request.receivablePlanId(),
                businessGuard.actor(), request.requestedAmount(), request.invoiceType(), request.taxRate(),
                request.buyerSnapshotJson(), StrUtil.maxLength(StrUtil.trimToNull(request.requesterNote()), 490),
                request.requesterFileIds(), requestKey, actor, actor,
                ChannelTenantContext.tenantId());
        businessGuard.record(request.opportunityId(), "finance_instruction", id, "create",
                null, Map.of("type", request.instructionType(), "amount", request.requestedAmount()),
                "发起" + ("issue_invoice".equals(request.instructionType()) ? "开票" : "查账") + "指令");
        return id;
    }

    /** 财务工作台：待办双队列 */
    public List<Map<String, Object>> pending(String instructionType) {
        businessGuard.requirePermission("channel:finance:instruction:handle");
        String sql = "SELECT i.id, i.instruction_type, i.opportunity_id, i.contract_id, i.receivable_plan_id,"
                + " i.requester_user_id, i.requested_amount, i.invoice_type, i.tax_rate, i.buyer_snapshot_json,"
                + " i.requester_note, i.requester_file_ids, i.create_time, op.name AS opportunity_name,"
                + " c.name AS contract_name, c.code AS contract_code,"
                // E-69：同渠道的指令聚在一起处理，卡头要报渠道名（可见性沿用下面 op 的规则）
                + " (SELECT cp.name FROM channel_party cp WHERE cp.id=op.primary_channel_party_id"
                + "   AND cp.tenant_id=op.tenant_id AND cp.deleted=0) channel_name,"
                + " op.primary_channel_party_id AS channel_party_id,"
                // 核实到账前一眼看清：这份合同总共多少、已收多少、这一期还差多少
                + " " + CONTRACT_RECEIVED + " contract_received,"
                + " " + EFFECTIVE_AMOUNT + " contract_amount,"
                + " (SELECT p.name FROM channel_receivable_plan p WHERE p.id=i.receivable_plan_id"
                + "   AND p.tenant_id=i.tenant_id AND p.deleted=0) plan_name,"
                + " (SELECT p.amount FROM channel_receivable_plan p WHERE p.id=i.receivable_plan_id"
                + "   AND p.tenant_id=i.tenant_id AND p.deleted=0) plan_amount,"
                + " (SELECT p.amount - " + PLAN_SETTLED + " FROM channel_receivable_plan p WHERE p.id=i.receivable_plan_id"
                + "   AND p.tenant_id=i.tenant_id AND p.deleted=0) plan_outstanding"
                + " FROM channel_finance_instruction i"
                + " JOIN channel_opportunity op ON op.id=i.opportunity_id AND op.tenant_id=i.tenant_id AND op.deleted=0"
                + " JOIN channel_contract c ON c.id=i.contract_id AND c.tenant_id=i.tenant_id AND c.deleted=0"
                + " WHERE i.tenant_id=? AND i.deleted=0 AND i.status='pending' AND (? IS NULL OR i.instruction_type=?)"
                + " AND " + businessGuard.visibility("op", false)
                + " ORDER BY i.create_time, i.id";
        return jdbcTemplate.queryForList(sql, ChannelTenantContext.tenantId(), instructionType, instructionType);
    }

    /**
     * E-85：财务「本周处理量」——本周与上周各开了几张票、核了几笔账、平均等了多久（从提出到处理完）。
     *
     * <p>口径与财务队列一致：只算已完成的指令，按 handled_time 归周；平均等待按小时取整（不到 1 小时记 0.1 小时）。
     */
    public java.util.Map<String, Object> weeklyThroughput() {
        businessGuard.requirePermission("channel:finance:instruction:handle");
        java.time.LocalDate week = java.time.LocalDate.now().with(java.time.DayOfWeek.MONDAY);
        java.time.LocalDate prev = week.minusWeeks(1);
        String sql = "SELECT instruction_type,"
                + " COUNT(*) AS cnt,"
                + " AVG(TIMESTAMPDIFF(MINUTE, create_time, handled_time)) AS avg_minutes"
                + " FROM channel_finance_instruction"
                + " WHERE tenant_id=? AND deleted=0 AND status='completed' AND handled_time>=? AND handled_time<?"
                + " GROUP BY instruction_type";
        java.time.LocalDateTime startCur = week.atStartOfDay();
        java.time.LocalDateTime endCur = week.plusWeeks(1).atStartOfDay();
        java.time.LocalDateTime startPrev = prev.atStartOfDay();
        java.util.Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("weekStart", week.toString());
        result.put("current", summarize(sql, ChannelTenantContext.tenantId(), startCur, endCur));
        result.put("previous", summarize(sql, ChannelTenantContext.tenantId(), startPrev, startCur));
        return result;
    }

    private java.util.Map<String, Object> summarize(String sql, Long tenant, java.time.LocalDateTime start, java.time.LocalDateTime end) {
        long invoice = 0;
        long receipt = 0;
        java.math.BigDecimal invoiceMinutes = java.math.BigDecimal.ZERO;
        java.math.BigDecimal receiptMinutes = java.math.BigDecimal.ZERO;
        for (java.util.Map<String, Object> row : jdbcTemplate.queryForList(sql, tenant, start, end)) {
            long count = ((Number) row.get("cnt")).longValue();
            java.math.BigDecimal avg = row.get("avg_minutes") == null ? java.math.BigDecimal.ZERO
                    : new java.math.BigDecimal(row.get("avg_minutes").toString());
            if ("issue_invoice".equals(row.get("instruction_type"))) {
                invoice = count;
                invoiceMinutes = avg;
            } else if ("check_receipt".equals(row.get("instruction_type"))) {
                receipt = count;
                receiptMinutes = avg;
            }
        }
        java.math.BigDecimal total = invoiceMinutes.multiply(java.math.BigDecimal.valueOf(invoice))
                .add(receiptMinutes.multiply(java.math.BigDecimal.valueOf(receipt)));
        long totalCount = invoice + receipt;
        java.math.BigDecimal avgHours = totalCount == 0 ? java.math.BigDecimal.ZERO
                : total.divide(java.math.BigDecimal.valueOf(totalCount * 60L), 1, java.math.RoundingMode.HALF_UP);
        java.util.Map<String, Object> item = new java.util.LinkedHashMap<>();
        item.put("invoiceCount", invoice);
        item.put("receiptCount", receipt);
        item.put("avgHours", avgHours);
        return item;
    }

    /** 我发起的指令与回执（商务看回执） */
    public List<Map<String, Object>> mine() {
        businessGuard.requirePermission("channel:finance:instruction:create");
        return jdbcTemplate.queryForList("SELECT i.*, op.name AS opportunity_name"
                        + " FROM channel_finance_instruction i"
                        + " JOIN channel_opportunity op ON op.id=i.opportunity_id AND op.tenant_id=i.tenant_id AND op.deleted=0"
                        + " WHERE i.tenant_id=? AND i.deleted=0 AND i.requester_user_id=?"
                        + " ORDER BY i.create_time DESC, i.id DESC LIMIT 50",
                ChannelTenantContext.tenantId(), businessGuard.actor());
    }

    /**
     * 确认已到账：一步完成「创建到账 → 确认到账 → 顺位核销」。
     *
     * <p>与一期手工操作完全同一条链路，同一事务；任何一步失败整笔回滚，
     * 不会留下半截到账单。实收少于报称金额时，可顺手发起手续费平账申请（交给总控审批）。
     */
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public ConfirmResult confirmReceipt(Long id, ReceiptConfirmRequest request) {
        businessGuard.requirePermission("channel:finance:instruction:handle");
        // 四期（B-16）：先对指令行加锁，再读状态。原来先读后锁，
        // 两个请求可以同时通过状态检查，各自建一张到账单。
        businessGuard.lock("channel_finance_instruction", id);
        Map<String, Object> instruction = load(id);
        if (!"check_receipt".equals(instruction.get("instruction_type"))) {
            throw exception(INVALID_STATE);
        }
        if (!"pending".equals(instruction.get("status"))) {
            throw exception(INVALID_STATE);
        }
        Long opportunityId = ((Number) instruction.get("opportunity_id")).longValue();
        businessGuard.lockOpportunityForFinance(opportunityId);
        businessGuard.amount(request.receivedAmount(), true);

        Long planId = resolveTargetPlan(instruction, request.planId());
        ReceiptSaveReqVO receipt = new ReceiptSaveReqVO();
        receipt.setOpportunityId(opportunityId);
        receipt.setCode("FIN-" + id + "-" + LocalDate.now().toString().replace("-", ""));
        receipt.setRequestKey("fin-ins-" + id);
        receipt.setPayerPartyId(request.payerPartyId());
        receipt.setAmount(request.receivedAmount());
        receipt.setCurrency("CNY");
        receipt.setReceivedTime((request.receivedDate() == null ? LocalDate.now() : request.receivedDate()).atStartOfDay());
        receipt.setRemark("财务指令池确认到账（指令 #" + id + "）");
        receipt.setStatus("draft");
        Long receiptId = receiptService.createReceipt(receipt);
        receiptService.confirmReceipt(receiptId, jdbcTemplate.queryForObject(
                "SELECT lock_version FROM channel_receipt WHERE id=?", Integer.class, receiptId));
        ReceiptAllocationSaveReqVO allocation = new ReceiptAllocationSaveReqVO();
        allocation.setReceiptId(receiptId);
        allocation.setReceivablePlanId(planId);
        allocation.setAmount(request.receivedAmount());
        allocation.setRequestKey("fin-ins-alloc-" + receiptId);
        allocationService.allocate(allocation);

        finish(id, "completed", receiptId, null, request.note());
        businessGuard.record(opportunityId, "finance_instruction", id, "confirm_receipt",
                null, Map.of("receiptId", receiptId, "amount", request.receivedAmount()), "财务确认已到账并核销");

        // 实收比报称少（常见是银行手续费）：勾了就顺手发起平账申请，交总控审批。
        // 返回的 bankFee 告诉前端这一步的结果（queued=提交后发起、skipped=缺附件、none=未勾选或没有差额）。
        String bankFee = "none";
        BigDecimal reported = (BigDecimal) instruction.get("requested_amount");
        BigDecimal gap = reported == null ? BigDecimal.ZERO : reported.subtract(request.receivedAmount());
        if (Boolean.TRUE.equals(request.withBankFee()) && gap.signum() > 0) {
            if (StrUtil.isBlank(request.deductionFileIds())) {
                bankFee = "skipped";
                appendReplyNoteNow(id, "（手续费平账需要凭证附件，已跳过自动发起，请在平账页带凭证补一张）");
            } else {
                // F-06：平账不能在外层事务里另开 REQUIRES_NEW——同线程会再次对同一 opportunity
                // 求 FOR UPDATE，导致自死锁。改为「事务提交后」再单独发起。
                scheduleBankFeeAfterCommit(id, planId, gap, request.deductionFileIds());
                bankFee = "queued";
            }
        }
        return new ConfirmResult(receiptId, bankFee);
    }

    /**
     * 在**事务提交后**发起手续费平账申请（F-06）。
     *
     * <p>原实现用 {@code REQUIRES_NEW} 在<b>同一线程</b>里单独开事务——但该线程仍持有外层事务对同一
     * opportunity 的 {@code FOR UPDATE}，新事务再去 {@code lockOpportunity} 就形成自死锁。
     * 这里改为注册 {@code TransactionSynchronization.afterCommit}：外层事务提交、锁释放后再发起。
     *
     * <p>R5-09：写进 reply_note 的只有业务提示，异常原文只进日志。
     */
    private void scheduleBankFeeAfterCommit(Long instructionId, Long planId, BigDecimal gap, String fileIds) {
        Runnable task = () -> {
            try {
                applyBankFee(instructionId, planId, gap, fileIds);
            } catch (RuntimeException feeError) {
                LOG.warn("[scheduleBankFeeAfterCommit][手续费平账发起失败 instructionId={}]", instructionId, feeError);
                safeAppendReplyNote(instructionId, "（手续费平账申请未自动发起，请手工在平账页带凭证补一张）");
            }
        };
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            task.run();
                        }
                    });
            return;
        }
        task.run();
    }

    /** 真正发起平账：始终在独立事务里跑。 */
    private void applyBankFee(Long instructionId, Long planId, BigDecimal gap, String fileIds) {
        var template = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
        template.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        template.executeWithoutResult(status -> deductionService.apply(
                new ChannelReceivableDeductionService.ApplyRequest(
                        planId, "bank_fee", gap, "银行手续费（指令池 #" + instructionId + "）", fileIds,
                        "fin-ins-fee-" + instructionId)));
    }

    /** 在当前事务内追加一句备注（缺附件这类无需另开事务的场景）。 */
    private void appendReplyNoteNow(Long instructionId, String note) {
        jdbcTemplate.update("UPDATE channel_finance_instruction SET reply_note=CONCAT(COALESCE(reply_note,''),?),"
                        + " updater=? WHERE id=? AND tenant_id=?",
                note, String.valueOf(businessGuard.actor()), instructionId, ChannelTenantContext.tenantId());
    }

    /** 追加业务提示：P2 用 REQUIRES_NEW 独立事务，避免 afterCommit 里再开同名事务产生问题/被主事务回滚影响。 */
    private void safeAppendReplyNote(Long instructionId, String note) {
        try {
            var template = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
            template.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            template.executeWithoutResult(status -> jdbcTemplate.update(
                    "UPDATE channel_finance_instruction SET reply_note=CONCAT(COALESCE(reply_note,''),?),"
                            + " updater=? WHERE id=? AND tenant_id=?",
                    note, String.valueOf(businessGuard.actorOrSystem()), instructionId,
                    ChannelTenantContext.tenantId()));
        } catch (RuntimeException ignored) {
            // 附注失败不应影响主流程；已记录主错误日志
        }
    }

    /** 暂未到账：退回发起人继续催客户 */
    @Transactional(rollbackFor = Exception.class)
    public void notArrived(Long id, String note) {
        businessGuard.requirePermission("channel:finance:instruction:handle");
        businessGuard.lock("channel_finance_instruction", id);
        Map<String, Object> instruction = load(id);
        // 四期：只对「待查账」且仍在 pending 的指令有效；已完成 / 已退回的不能再改
        if (!"check_receipt".equals(instruction.get("instruction_type"))
                || !"pending".equals(instruction.get("status"))) {
            throw exception(INVALID_STATE);
        }
        Long opportunityId = ((Number) instruction.get("opportunity_id")).longValue();
        businessGuard.lockOpportunityForFinance(opportunityId);
        finish(id, "not_arrived", null, null, note);
        businessGuard.record(opportunityId, "finance_instruction", id, "not_arrived", null,
                Map.of("note", StrUtil.blankToDefault(note, "")), "财务回复：暂未到账");
    }

    /**
     * 已开出并回传：创建并签发发票（自动按期次顺位分摊），附件回传给发起商务。
     */
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long issueInvoice(Long id, InvoiceIssuedRequest request) {
        businessGuard.requirePermission("channel:finance:instruction:handle");
        businessGuard.lock("channel_finance_instruction", id);
        Map<String, Object> instruction = load(id);
        if (!"issue_invoice".equals(instruction.get("instruction_type")) || !"pending".equals(instruction.get("status"))) {
            throw exception(INVALID_STATE);
        }
        Long opportunityId = ((Number) instruction.get("opportunity_id")).longValue();
        businessGuard.lockOpportunityForFinance(opportunityId);
        businessGuard.amount(request.amount(), true);

        InvoiceSaveReqVO invoice = new InvoiceSaveReqVO();
        invoice.setReceivablePlanId(planId(instruction));
        invoice.setRequestKey("fin-ins-inv-" + id);
        invoice.setInvoiceType(StrUtil.blankToDefault(request.invoiceType(), "normal"));
        invoice.setAmount(request.amount());
        invoice.setOwnerUserId(businessGuard.actor());
        invoice.setRemark("财务指令池开出（指令 #" + id + "）");
        Long invoiceId = invoiceService.saveDraft(invoice);

        InvoiceIssueReqVO issue = new InvoiceIssueReqVO();
        issue.setId(invoiceId);
        issue.setLockVersion(jdbcTemplate.queryForObject("SELECT lock_version FROM channel_invoice WHERE id=?", Integer.class, invoiceId));
        issue.setInvoiceNo(StrUtil.blankToDefault(request.invoiceNo(), "原表未记录"));
        // R2-10：财务指令未带开票日的，留空（前端显示「原表未记录」），不拿指令完成当天冒充
        issue.setIssuedDate(request.issuedDate());
        invoiceService.issue(issue);

        finish(id, "completed", null, invoiceId, request.note());
        jdbcTemplate.update("UPDATE channel_finance_instruction SET reply_file_ids=?, updater=?"
                        + " WHERE id=? AND tenant_id=? AND deleted=0",
                request.replyFileIds(), String.valueOf(businessGuard.actor()), id, ChannelTenantContext.tenantId());
        businessGuard.record(opportunityId, "finance_instruction", id, "issue_invoice",
                null, Map.of("invoiceId", invoiceId, "amount", request.amount()), "财务开票并回传");
        return invoiceId;
    }

    /**
     * 把指令收口到终态。
     *
     * <p>四期修复：原来 UPDATE 不带状态条件，「暂未到账」作用在已完成的指令上时，
     * 会把它改成 not_arrived，而 result_receipt_id 还留着——状态和结果自相矛盾。
     * 现在只允许从 pending 迁移，影响行数为 0 视为冲突。
     */
    private void finish(Long id, String status, Long receiptId, Long invoiceId, String note) {
        int updated = jdbcTemplate.update("UPDATE channel_finance_instruction SET status=?,"
                        + " result_receipt_id=COALESCE(?,result_receipt_id),"
                        + " result_invoice_id=COALESCE(?,result_invoice_id), reply_note=?, handled_by=?, handled_time=?,"
                        + " updater=? WHERE id=? AND tenant_id=? AND deleted=0 AND status='pending'",
                status, receiptId, invoiceId, StrUtil.maxLength(StrUtil.trimToNull(note), 490),
                businessGuard.actor(), LocalDateTime.now(), String.valueOf(businessGuard.actor()), id,
                ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_STATE);
        }
    }

    private Map<String, Object> load(Long id) {
        return jdbcTemplate.queryForList("SELECT * FROM channel_finance_instruction WHERE id=? AND tenant_id=? AND deleted=0",
                        id, ChannelTenantContext.tenantId())
                .stream().findFirst().orElseThrow(() -> exception(INVALID_REFERENCE));
    }

    /**
     * 核销目标期次：财务在面板里点了「这一笔核到第 N 期」就用它，否则沿用自动规则。
     *
     * <p>手动指定也要校验：必须是同一份合同的、有效、且确实还没收清——
     * 否则财务手滑点到已收齐的期次，核销会因超收被拒，报错还看不出是选错了哪一期。
     */
    private Long resolveTargetPlan(Map<String, Object> instruction, Long requestedPlanId) {
        if (requestedPlanId == null) {
            return planId(instruction);
        }
        Long contractId = ((Number) instruction.get("contract_id")).longValue();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT p.id, p.amount - COALESCE((SELECT SUM(a.amount) FROM channel_receipt_allocation a"
                        + "   WHERE a.receivable_plan_id=p.id AND a.tenant_id=p.tenant_id AND a.deleted=0 AND a.status='active'),0)"
                        + " - COALESCE((SELECT SUM(d.amount) FROM channel_receivable_deduction d"
                        + "   WHERE d.receivable_plan_id=p.id AND d.tenant_id=p.tenant_id AND d.deleted=0"
                        + "   AND d.status='approved'),0) AS outstanding"
                        + " FROM channel_receivable_plan p WHERE p.id=? AND p.contract_id=? AND p.tenant_id=?"
                        + " AND p.deleted=0 AND p.status='active'",
                requestedPlanId, contractId, ChannelTenantContext.tenantId());
        if (rows.isEmpty()) {
            throw new ServiceException(INVALID_REFERENCE.getCode(), "这一期不属于该合同，或已取消，请重新选");
        }
        BigDecimal outstanding = (BigDecimal) rows.getFirst().get("outstanding");
        if (outstanding == null || outstanding.signum() <= 0) {
            throw new ServiceException(INVALID_STATE.getCode(), "这一期已经收清了，请选还没收清的那一期");
        }
        return requestedPlanId;
    }

    private Long planId(Map<String, Object> instruction) {
        Object planId = instruction.get("receivable_plan_id");
        if (planId != null) {
            return ((Number) planId).longValue();
        }
        // 四期（D-8）：原来取「第一个有效期次」，第一期收完之后每次再确认到账都会在核销时报金额不符。
        // 改为取「第一笔还没收清的期次」：计划金额 - 已核销 - 已批准扣减 > 0。
        List<Long> ids = jdbcTemplate.queryForList(
                "SELECT p.id FROM channel_receivable_plan p WHERE p.contract_id=? AND p.tenant_id=?"
                        + " AND p.deleted=0 AND p.status='active'"
                        + " AND p.amount - COALESCE((SELECT SUM(a.amount) FROM channel_receipt_allocation a"
                        + "   WHERE a.receivable_plan_id=p.id AND a.tenant_id=p.tenant_id AND a.deleted=0),0)"
                        + " - COALESCE((SELECT SUM(d.amount) FROM channel_receivable_deduction d"
                        + "   WHERE d.receivable_plan_id=p.id AND d.tenant_id=p.tenant_id AND d.deleted=0"
                        + "   AND d.status='approved'),0) > 0"
                        + " ORDER BY p.installment_no, p.id LIMIT 1", Long.class,
                ((Number) instruction.get("contract_id")).longValue(), ChannelTenantContext.tenantId());
        if (ids.isEmpty()) {
            throw new ServiceException(INVALID_REFERENCE.getCode(), "该合同的应收期次都已收清，或还没有排期，请先在「收」里确认");
        }
        return ids.get(0);
    }

    private void requireOwnSignedContract(Long contractId, Long opportunityId) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_contract c WHERE c.id=? AND c.opportunity_id=?"
                        + " AND c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND " + ChannelAmountSql.SIGNED,
                Integer.class, contractId, opportunityId, ChannelTenantContext.tenantId());
        if (count == null || count == 0) {
            throw exception(INVALID_REFERENCE);
        }
    }

    /**
     * 确认到账结果。
     *
     * @param receiptId 生成的到账单编号
     * @param bankFee   手续费平账状态：queued（已排队提交后发起）/ skipped（缺附件未发起）/ none（未勾选或无差额）
     */
    public record ConfirmResult(Long receiptId, String bankFee) {
    }

    /** 发起指令入参 */
    public record Request(String instructionType, Long opportunityId, Long contractId, Long receivablePlanId,
                          BigDecimal requestedAmount, String invoiceType, BigDecimal taxRate, String buyerSnapshotJson,
                          String requesterNote, String requesterFileIds, String requestKey) {
    }

    /**
     * 财务确认到账入参。
     *
     * <p>四期新增 {@code deductionFileIds}：勾选「手续费平账」时要附的凭证（平账申请必填附件）。
     * 不传就不自动发起平账，只在指令备注里提示财务手工补一张。
     */
    public record ReceiptConfirmRequest(BigDecimal receivedAmount, LocalDate receivedDate, Long payerPartyId,
                                       String note, Boolean withBankFee, String deductionFileIds,
                                       /** 财务核对后手动指定核销到哪一期；不传按「最早未收清」自动选 */
                                       Long planId) {

        /** 兼容老调用方：不带凭证时不会自动发起手续费平账 */
        public ReceiptConfirmRequest(BigDecimal receivedAmount, LocalDate receivedDate, Long payerPartyId,
                                     String note, Boolean withBankFee) {
            this(receivedAmount, receivedDate, payerPartyId, note, withBankFee, null, null);
        }
    }

    /** 财务开票回传入参 */
    public record InvoiceIssuedRequest(BigDecimal amount, String invoiceNo, LocalDate issuedDate, String invoiceType,
                                       String replyFileIds, String note) {
    }
}
