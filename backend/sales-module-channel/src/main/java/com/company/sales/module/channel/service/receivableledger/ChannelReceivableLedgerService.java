package com.company.sales.module.channel.service.receivableledger;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerInvoiceNoRespVO;
import com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerInvoicePlanRespVO;
import com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerPageReqVO;
import com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerRespVO;
import com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerSummaryRespVO;
import com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerUnallocatedRespVO;
import com.company.sales.module.channel.controller.admin.receivableplan.vo.ReceivablePlanSaveReqVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.receivableplan.ReceivablePlanService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_AMOUNT;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.*;

/**
 * 回款台账（三目录优化）：每行一份已签本方合同，回答「钱卡在哪一步、下一步做什么」。
 *
 * <p>口径全部复用 {@link com.company.sales.module.channel.service.amount.ChannelAmountSql}：
 * 合同额 = EFFECTIVE_AMOUNT，已开票 = CONTRACT_INVOICED，已收 = CONTRACT_RECEIVED，逾期 = 计划 PLAN_OVERDUE 部分的未核销金额。
 * 逾期用 PLAN_OVERDUE（到期已过且未核销完），与提醒规则的阈值天数是两回事。
 */
@Service
public class ChannelReceivableLedgerService {

    /** 导入补登发票的占位发票号 */
    public static final String IMPORTED_INVOICE_NO = "原表未记录";

    private static final String OVERDUE = "(SELECT COALESCE(SUM(p.amount - " + PLAN_SETTLED + "),0)"
            + " FROM channel_receivable_plan p WHERE p.contract_id=c.id AND p.tenant_id=c.tenant_id AND p.deleted=0"
            + " AND p.status='active' AND (" + PLAN_OVERDUE + "))";
    private static final String EARLIEST_DUE = "(SELECT MIN(p.due_date) FROM channel_receivable_plan p"
            + " WHERE p.contract_id=c.id AND p.tenant_id=c.tenant_id AND p.deleted=0 AND p.status='active' AND (" + PLAN_OVERDUE + "))";
    private static final String LAST_INVOICE = "(SELECT MAX(i.issued_date) FROM channel_invoice i"
            + " WHERE i.contract_id=c.id AND i.tenant_id=c.tenant_id AND i.deleted=0 AND i.status='issued')";

    private static final String INNER = "SELECT c.id contract_id, c.opportunity_id, op.name opportunity_name,"
            + " op.primary_channel_party_id channel_party_id, ch.name channel_name, c.signed_date,"
            + " " + EFFECTIVE_AMOUNT + " contract_amount, " + CONTRACT_INVOICED + " invoiced, " + CONTRACT_RECEIVED + " received, " + CONTRACT_DEDUCTED + " deducted,"
            + " " + OVERDUE + " overdue, " + EARLIEST_DUE + " earliest_due, " + LAST_INVOICE + " last_invoice_date"
            + " FROM channel_contract c"
            + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
            + " LEFT JOIN channel_party ch ON ch.id=op.primary_channel_party_id AND ch.tenant_id=op.tenant_id"
            + " WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND " + SIGNED;

    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private ReceivablePlanService planService;

    /** 台账口径 + 数据可见范围（按商机负责人/部门/协作成员），避免直连 SQL 绕过数据权限 */
    private String inner() {
        return INNER + " AND " + businessGuard.visibility("op", false);
    }

    public PageResult<ReceivableLedgerRespVO> list(ReceivableLedgerPageReqVO request) {
        businessGuard.requirePermission("channel:receivable-plan:query");
        List<Object> args = new ArrayList<>();
        args.add(ChannelTenantContext.tenantId()); // INNER 的第一个 ? 是 tenant
        StringBuilder inner = new StringBuilder(inner());
        if (request.getChannelPartyId() != null) {
            inner.append(" AND op.primary_channel_party_id=?");
            args.add(request.getChannelPartyId());
        }
        if (StrUtil.isNotBlank(request.getKeyword())) {
            inner.append(" AND (op.name LIKE ? OR c.code LIKE ?)");
            args.add("%" + request.getKeyword().trim() + "%");
            args.add("%" + request.getKeyword().trim() + "%");
        }
        String where = focusWhere(request.getFocus());
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM (" + inner + ") t" + where, Long.class, args.toArray());
        int pageNo = request.getPageNo() == null || request.getPageNo() < 1 ? 1 : request.getPageNo();
        int pageSize = request.getPageSize() == null || request.getPageSize() < 1 ? 10 : request.getPageSize();
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((pageNo - 1) * pageSize);
        List<ReceivableLedgerRespVO> rows = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT * FROM (" + inner + ") t" + where
                + " ORDER BY t.overdue DESC, t.earliest_due ASC, t.contract_id DESC LIMIT ? OFFSET ?", pageArgs.toArray())) {
            rows.add(vo(row));
        }
        return new PageResult<>(rows, total == null ? 0L : total);
    }

    public ReceivableLedgerSummaryRespVO summary() {
        businessGuard.requirePermission("channel:receivable-plan:query");
        Map<String, Object> row = jdbcTemplate.queryForMap("SELECT COALESCE(SUM(t.contract_amount),0) contract_amount,"
                + " COALESCE(SUM(t.received),0) received, COALESCE(SUM(t.deducted),0) deducted, COALESCE(SUM(GREATEST(t.invoiced - t.received - t.deducted,0)),0) invoiced_unreceived,"
                + " COALESCE(SUM(t.overdue),0) overdue,"
                + " SUM(CASE WHEN t.received + t.deducted < t.contract_amount THEN 1 ELSE 0 END) c_all,"
                + " SUM(CASE WHEN t.invoiced = 0 THEN 1 ELSE 0 END) c_signed_not_invoiced,"
                + " SUM(CASE WHEN t.invoiced > t.received + t.deducted THEN 1 ELSE 0 END) c_invoiced_not_received,"
                + " SUM(CASE WHEN t.overdue > 0 THEN 1 ELSE 0 END) c_overdue"
                + " FROM (" + inner() + ") t", ChannelTenantContext.tenantId());
        ReceivableLedgerSummaryRespVO vo = new ReceivableLedgerSummaryRespVO();
        vo.setContractAmount(decimal(row.get("contract_amount")));
        vo.setReceived(decimal(row.get("received")));
        vo.setDeducted(decimal(row.get("deducted")));
        vo.setInvoicedUnreceived(decimal(row.get("invoiced_unreceived")));
        vo.setOverdue(decimal(row.get("overdue")));
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("all", intOf(row.get("c_all")));
        counts.put("signed_not_invoiced", intOf(row.get("c_signed_not_invoiced")));
        counts.put("invoiced_not_received", intOf(row.get("c_invoiced_not_received")));
        counts.put("overdue", intOf(row.get("c_overdue")));
        Map<String, Object> delivering = jdbcTemplate.queryForMap("SELECT COALESCE(SUM(plan.amount),0) amount,"
                + " COUNT(DISTINCT project.id) projects FROM channel_receivable_plan plan"
                + " JOIN channel_project project ON project.own_contract_id=plan.contract_id"
                + " AND project.tenant_id=plan.tenant_id AND project.deleted=0"
                + " JOIN channel_opportunity op2 ON op2.id=project.opportunity_id AND op2.tenant_id=plan.tenant_id"
                + " AND op2.deleted=0"
                + " WHERE plan.tenant_id=? AND plan.deleted=0 AND plan.status='active' AND plan.trigger_type='milestone'"
                + " AND project.status NOT IN ('accepted','closed') AND " + businessGuard.visibility("op2", false),
                ChannelTenantContext.tenantId());
        vo.setDelivering(decimal(delivering.get("amount")));
        vo.setDeliveringProjects(intOf(delivering.get("projects")));
        counts.put("unallocated", unallocated(null).size());
        counts.put("invoice_no_missing", invoiceNoMissing(null).size());
        vo.setCounts(counts);
        return vo;
    }

    /** 到账未核销：到账金额 − active 核销合计 > 0，按到账记录列出 */
    public List<ReceivableLedgerUnallocatedRespVO> unallocated(Long channelPartyId) {
        businessGuard.requirePermission("channel:receivable-plan:query");
        List<Object> args = new ArrayList<>();
        args.add(ChannelTenantContext.tenantId());
        StringBuilder sql = new StringBuilder("SELECT r.id, r.opportunity_id, op.name opportunity_name, r.amount, r.received_time,"
                + " (r.amount - COALESCE((SELECT SUM(a.amount) FROM channel_receipt_allocation a WHERE a.receipt_id=r.id"
                + " AND a.tenant_id=r.tenant_id AND a.deleted=0 AND a.status='active'),0)) unallocated"
                + " FROM channel_receipt r"
                + " LEFT JOIN channel_opportunity op ON op.id=r.opportunity_id AND op.tenant_id=r.tenant_id AND op.deleted=0"
                + " WHERE r.tenant_id=? AND r.deleted=0 AND r.status='confirmed' AND " + businessGuard.visibility("op", false));
        if (channelPartyId != null) {
            sql.append(" AND op.primary_channel_party_id=?");
            args.add(channelPartyId);
        }
        sql.append(" HAVING unallocated > 0 ORDER BY unallocated DESC");
        List<ReceivableLedgerUnallocatedRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            ReceivableLedgerUnallocatedRespVO vo = new ReceivableLedgerUnallocatedRespVO();
            vo.setReceiptId(((Number) row.get("id")).longValue());
            vo.setOpportunityId(row.get("opportunity_id") == null ? null : ((Number) row.get("opportunity_id")).longValue());
            vo.setOpportunityName((String) row.get("opportunity_name"));
            vo.setAmount(decimal(row.get("amount")));
            vo.setUnallocated(decimal(row.get("unallocated")));
            vo.setReceivedTime(dateTime(row.get("received_time")));
            result.add(vo);
        }
        return result;
    }

    /** 发票号待补：已开票但发票号是导入占位「原表未记录」 */
    public List<ReceivableLedgerInvoiceNoRespVO> invoiceNoMissing(Long channelPartyId) {
        businessGuard.requirePermission("channel:receivable-plan:query");
        List<Object> args = new ArrayList<>();
        args.add(ChannelTenantContext.tenantId());
        args.add(IMPORTED_INVOICE_NO);
        StringBuilder sql = new StringBuilder("SELECT i.id, i.opportunity_id, op.name opportunity_name, i.amount, i.issued_date, i.lock_version"
                + " FROM channel_invoice i"
                + " LEFT JOIN channel_opportunity op ON op.id=i.opportunity_id AND op.tenant_id=i.tenant_id AND op.deleted=0"
                + " WHERE i.tenant_id=? AND i.deleted=0 AND i.status='issued' AND i.invoice_no=?"
                + " AND " + businessGuard.visibility("op", false));
        if (channelPartyId != null) {
            sql.append(" AND op.primary_channel_party_id=?");
            args.add(channelPartyId);
        }
        sql.append(" ORDER BY i.issued_date, i.id");
        List<ReceivableLedgerInvoiceNoRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            ReceivableLedgerInvoiceNoRespVO vo = new ReceivableLedgerInvoiceNoRespVO();
            vo.setInvoiceId(((Number) row.get("id")).longValue());
            vo.setOpportunityId(row.get("opportunity_id") == null ? null : ((Number) row.get("opportunity_id")).longValue());
            vo.setOpportunityName((String) row.get("opportunity_name"));
            vo.setAmount(decimal(row.get("amount")));
            vo.setIssuedDate(row.get("issued_date") == null ? null : ((Date) row.get("issued_date")).toLocalDate());
            vo.setLockVersion(row.get("lock_version") == null ? null : ((Number) row.get("lock_version")).intValue());
            result.add(vo);
        }
        return result;
    }

    /** 该合同生效中的应收计划（开票前用来决定锁定哪一期） */
    public List<ReceivableLedgerInvoicePlanRespVO> invoicePlans(Long contractId) {
        businessGuard.requirePermission("channel:receivable-plan:query");
        return jdbcTemplate.query("SELECT id, installment_no, name, amount, due_date, status FROM channel_receivable_plan"
                        + " WHERE contract_id=? AND tenant_id=? AND deleted=0 AND status='active' ORDER BY installment_no, id",
                (rs, index) -> {
                    ReceivableLedgerInvoicePlanRespVO vo = new ReceivableLedgerInvoicePlanRespVO();
                    vo.setId(rs.getLong("id"));
                    vo.setInstallmentNo(rs.getObject("installment_no") == null ? null : rs.getInt("installment_no"));
                    vo.setName(rs.getString("name"));
                    vo.setAmount(rs.getBigDecimal("amount"));
                    Date due = rs.getDate("due_date");
                    vo.setDueDate(due == null ? null : due.toLocalDate());
                    vo.setStatus(rs.getString("status"));
                    return vo;
                }, contractId, ChannelTenantContext.tenantId());
    }

    /**
     * 签了未开票但还没有应收计划时，按合同额补建一期全款应收计划，返回计划编号供开票表单锁定。
     * 开票必须挂在某一期应收计划上，否则用户无从选择。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createFullPlan(Long contractId) {
        businessGuard.requirePermission("channel:receivable-plan:create");
        Long tenantId = ChannelTenantContext.tenantId();
        BigDecimal amount = jdbcTemplate.queryForObject("SELECT " + EFFECTIVE_AMOUNT
                        + " FROM channel_contract c WHERE c.id=? AND c.tenant_id=? AND c.deleted=0",
                BigDecimal.class, contractId, tenantId);
        if (amount == null || amount.signum() <= 0) {
            throw exception(INVALID_AMOUNT);
        }
        ReceivablePlanSaveReqVO request = new ReceivablePlanSaveReqVO();
        request.setContractId(contractId);
        request.setInstallmentNo(1);
        request.setName("全款");
        request.setAmount(amount);
        request.setCurrency("CNY");
        // 触发依据：挂到项目的终验里程碑（应收挂里程碑才不会被当成逾期）。
        // 项目还没有里程碑时退回「合同签署后按账期」，至少是个合法触发。
        Long acceptanceId = finalMilestoneId(contractId, tenantId);
        if (acceptanceId != null) {
            request.setTriggerType("milestone");
            request.setAcceptanceId(acceptanceId);
            request.setTriggerDescription("签了未开票，按合同额补建全款计划（挂终验里程碑）");
        } else {
            request.setTriggerType("signing");
            request.setTriggerDescription("签了未开票，按合同额补建全款计划（合同签署后按账期）");
        }
        request.setStatus("active");
        request.setOwnerUserId(businessGuard.actor());
        return planService.createReceivablePlan(request);
    }

    /** 本合同所属项目的终验里程碑编号；项目还没有里程碑时返回 null */
    private Long finalMilestoneId(Long contractId, Long tenantId) {
        List<Long> ids = jdbcTemplate.queryForList("SELECT a.id FROM channel_acceptance a"
                        + " JOIN channel_project p ON p.id=a.project_id AND p.tenant_id=a.tenant_id"
                        + " WHERE p.own_contract_id=? AND p.tenant_id=? AND p.deleted=0"
                        + " AND a.deleted=0 AND a.kind='final' ORDER BY a.sort_no, a.id LIMIT 1",
                Long.class, contractId, tenantId);
        return ids.isEmpty() ? null : ids.get(0);
    }

    private static String focusWhere(String focus) {
        return switch (focus == null ? "all" : focus) {
            case "signed_not_invoiced" -> " WHERE t.invoiced = 0";
            case "invoiced_not_received" -> " WHERE t.invoiced > t.received + t.deducted";
            case "overdue" -> " WHERE t.overdue > 0";
            default -> " WHERE t.received + t.deducted < t.contract_amount"; // all：全部未收齐
        };
    }

    private ReceivableLedgerRespVO vo(Map<String, Object> row) {
        ReceivableLedgerRespVO vo = new ReceivableLedgerRespVO();
        vo.setContractId(((Number) row.get("contract_id")).longValue());
        vo.setOpportunityId(row.get("opportunity_id") == null ? null : ((Number) row.get("opportunity_id")).longValue());
        vo.setOpportunityName((String) row.get("opportunity_name"));
        vo.setChannelPartyId(row.get("channel_party_id") == null ? null : ((Number) row.get("channel_party_id")).longValue());
        vo.setChannelName((String) row.get("channel_name"));
        vo.setContractAmount(decimal(row.get("contract_amount")));
        vo.setInvoiced(decimal(row.get("invoiced")));
        vo.setReceived(decimal(row.get("received")));
        vo.setDeducted(decimal(row.get("deducted")));
        vo.setOverdue(decimal(row.get("overdue")));
        vo.setUninvoiced(vo.getContractAmount().subtract(vo.getInvoiced()).max(BigDecimal.ZERO));
        vo.setInvoicedUnreceived(vo.getInvoiced().subtract(vo.getReceived()).subtract(vo.getDeducted()).max(BigDecimal.ZERO));
        if (vo.getOverdue().signum() > 0) {
            vo.setStuckWhere("overdue");
            vo.setNextAction("receipt");
            vo.setStuckDays(days(row.get("earliest_due")));
        } else if (vo.getInvoicedUnreceived().signum() > 0) {
            vo.setStuckWhere("invoiced_not_received");
            vo.setNextAction("receipt");
            vo.setStuckDays(days(row.get("last_invoice_date")));
        } else if (vo.getUninvoiced().signum() > 0) {
            vo.setStuckWhere("signed_not_invoiced");
            vo.setNextAction("invoice");
            vo.setStuckDays(days(row.get("signed_date")));
        } else {
            vo.setStuckWhere("settled");
        }
        return vo;
    }

    private static int days(Object value) {
        LocalDate date = value == null ? null : (value instanceof Date d ? d.toLocalDate() : (LocalDate) value);
        return date == null ? 0 : (int) Math.max(0, ChronoUnit.DAYS.between(date, LocalDate.now()));
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value instanceof BigDecimal b ? b : new BigDecimal(value.toString());
    }

    private static int intOf(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }

    private static LocalDateTime dateTime(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof Timestamp t ? t.toLocalDateTime() : (LocalDateTime) value;
    }

}
