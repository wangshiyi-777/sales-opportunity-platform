package com.company.sales.module.channel.service.receivableledger;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerChaseRespVO;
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
import static com.company.sales.module.channel.enums.ErrorCodeConstants.BUSINESS_ACCESS_DENIED;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.CONTRACT_NOT_EXISTS;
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

    /** 记录型列表（到账未核销、发票号待补）单次返回上限 */
    public static final int LEDGER_RECORD_LIMIT = 500;

    private static final String OVERDUE = "(SELECT COALESCE(SUM(p.amount - " + PLAN_SETTLED + "),0)"
            + " FROM channel_receivable_plan p WHERE p.contract_id=c.id AND p.tenant_id=c.tenant_id AND p.deleted=0"
            + " AND p.status='active' AND (" + PLAN_OVERDUE + "))";
    private static final String EARLIEST_DUE = "(SELECT MIN(p.due_date) FROM channel_receivable_plan p"
            + " WHERE p.contract_id=c.id AND p.tenant_id=c.tenant_id AND p.deleted=0 AND p.status='active' AND (" + PLAN_OVERDUE + "))";
    /** 最早一张已开票发票的开票日：与前端「开票未收：从最早一张发票的日期算」提示一致，也符合催款「先开先催」优先级 */
    private static final String FIRST_INVOICE = "(SELECT MIN(i.issued_date) FROM channel_invoice i"
            + " WHERE i.contract_id=c.id AND i.tenant_id=c.tenant_id AND i.deleted=0 AND i.status='issued')";

    private static final String INNER = "SELECT c.id contract_id, c.code contract_code, c.opportunity_id, op.name opportunity_name,"
            + " op.primary_channel_party_id channel_party_id, ch.name channel_name, c.signed_date,"
            + " " + EFFECTIVE_AMOUNT + " contract_amount, " + CONTRACT_INVOICED + " invoiced, " + CONTRACT_RECEIVED + " received, " + CONTRACT_DEDUCTED + " deducted,"
            + " " + OVERDUE + " overdue, " + EARLIEST_DUE + " earliest_due, " + FIRST_INVOICE + " first_invoice_date,"
            // 渠道主联系人：一次 LEFT JOIN 取到，避免每行两次相关子查询
            + " main_contact.name contact_name, main_contact.phone contact_phone,"
            // 最近一次催款：催款日志或跟进，取两者最新
            + " GREATEST("
            + " COALESCE((SELECT MAX(cl.log_date) FROM channel_collection_log cl"
            + "   WHERE cl.opportunity_id=c.opportunity_id AND cl.tenant_id=c.tenant_id AND cl.deleted=0), '1970-01-01'),"
            + " COALESCE((SELECT DATE(MAX(f.occurred_time)) FROM channel_follow_up f"
            + "   WHERE f.opportunity_id=c.opportunity_id AND f.tenant_id=c.tenant_id AND f.deleted=0), '1970-01-01')"
            + " ) last_touch"
            + " FROM channel_contract c"
            + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
            + " LEFT JOIN channel_party ch ON ch.id=op.primary_channel_party_id AND ch.tenant_id=op.tenant_id"
            + " LEFT JOIN (SELECT pc.party_id, pc.tenant_id, pc.name, pc.phone FROM channel_party_contact pc"
            + "   WHERE pc.deleted=0 AND NOT EXISTS (SELECT 1 FROM channel_party_contact newer"
            + "     WHERE newer.party_id=pc.party_id AND newer.tenant_id=pc.tenant_id AND newer.deleted=0"
            + "     AND (newer.is_primary > pc.is_primary OR (newer.is_primary = pc.is_primary AND newer.id < pc.id)))) main_contact"
            + "   ON main_contact.party_id=op.primary_channel_party_id AND main_contact.tenant_id=op.tenant_id"
            + " WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND " + SIGNED;

    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private ReceivablePlanService planService;
    @Resource private com.company.sales.module.channel.service.permission.ChannelAccessContext accessContext;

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
        // 只看「从没催过」：这一单既没有催款日志，也没有跟进记录。
        // 租户值走参数绑定而不是拼字符串，避免给未来留注入面。
        List<Object> whereArgs = new ArrayList<>();
        if (Boolean.TRUE.equals(request.getNeverTouched())) {
            where += (where.contains(" WHERE") ? " AND " : " WHERE ")
                    + "NOT EXISTS (SELECT 1 FROM channel_collection_log cl"
                    + "   WHERE cl.opportunity_id=t.opportunity_id AND cl.tenant_id=? AND cl.deleted=0)"
                    + " AND NOT EXISTS (SELECT 1 FROM channel_follow_up f"
                    + "   WHERE f.opportunity_id=t.opportunity_id AND f.tenant_id=? AND f.deleted=0)";
            whereArgs.add(ChannelTenantContext.tenantId());
            whereArgs.add(ChannelTenantContext.tenantId());
        }
        // 只看 90 天以上的老逾期：与汇总「其中 90 天以上」逐期同口径——
        // 这一单里存在「90 天前就已到期且仍未收清」的期次。用合同最早到期日会把同合同里刚到期的一期也带上，金额会虚高。
        if (Boolean.TRUE.equals(request.getOver90())) {
            where += (where.contains(" WHERE") ? " AND " : " WHERE ")
                    + "EXISTS (SELECT 1 FROM channel_receivable_plan p"
                    + "   WHERE p.contract_id=t.contract_id AND p.tenant_id=? AND p.deleted=0 AND p.status='active'"
                    + "   AND p.due_date IS NOT NULL AND p.due_date < DATE_SUB(CURRENT_DATE, INTERVAL 90 DAY)"
                    + "   AND p.amount > " + PLAN_SETTLED + ")";
            whereArgs.add(ChannelTenantContext.tenantId());
        }
        List<Object> countArgs = new ArrayList<>(args);
        countArgs.addAll(whereArgs);
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM (" + inner + ") t" + where, Long.class, countArgs.toArray());
        int pageNo = request.getPageNo() == null || request.getPageNo() < 1 ? 1 : request.getPageNo();
        int pageSize = request.getPageSize() == null || request.getPageSize() < 1 ? 10 : request.getPageSize();
        List<Object> pageArgs = new ArrayList<>(countArgs);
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
                + " SUM(CASE WHEN t.overdue > 0 THEN 1 ELSE 0 END) c_overdue,"
                // 逾期里拖了 90 天以上的部分：按「期次」逐条判断，
                // 同一合同里刚到期的那几期不能被算进老账（用合同最早的到期日会多算）。
                + " COALESCE((SELECT SUM(p.amount - " + PLAN_SETTLED + ") FROM channel_receivable_plan p"
                + "   JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id AND c.deleted=0"
                + "   JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                + "   WHERE p.tenant_id=? AND p.deleted=0 AND p.status='active' AND c.kind='own' AND " + SIGNED
                + "   AND p.due_date IS NOT NULL AND p.due_date < DATE_SUB(CURRENT_DATE, INTERVAL 90 DAY)"
                + "   AND p.amount > " + PLAN_SETTLED
                + "   AND " + businessGuard.visibility("op", false) + "),0) overdue_90"
                + " FROM (" + inner() + ") t", ChannelTenantContext.tenantId(), ChannelTenantContext.tenantId());
        ReceivableLedgerSummaryRespVO vo = new ReceivableLedgerSummaryRespVO();
        vo.setContractAmount(decimal(row.get("contract_amount")));
        vo.setReceived(decimal(row.get("received")));
        vo.setDeducted(decimal(row.get("deducted")));
        vo.setInvoicedUnreceived(decimal(row.get("invoiced_unreceived")));
        vo.setOverdue(decimal(row.get("overdue")));
        vo.setOverdueOver90(decimal(row.get("overdue_90")));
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
        // 只要条数：不再为了计数把整张列表（含「能核到哪」子查询）拉回来
        counts.put("unallocated", unallocatedCount());
        counts.put("invoice_no_missing", invoiceNoMissingCount());
        vo.setCounts(counts);
        // 逾期分布：前 3 个渠道，让财务一眼看出该先找谁
        vo.setOverdueByChannel(jdbcTemplate.query("SELECT t.channel_party_id, t.channel_name, SUM(t.overdue) overdue,"
                + " COUNT(*) contract_count FROM (" + inner() + ") t WHERE t.overdue > 0"
                + " GROUP BY t.channel_party_id, t.channel_name ORDER BY overdue DESC LIMIT 3",
                (rs, index) -> {
                    ReceivableLedgerSummaryRespVO.ChannelOverdue item = new ReceivableLedgerSummaryRespVO.ChannelOverdue();
                    item.setChannelPartyId(rs.getObject("channel_party_id") == null ? null : rs.getLong("channel_party_id"));
                    item.setChannelName(rs.getString("channel_name"));
                    item.setOverdue(rs.getBigDecimal("overdue"));
                    item.setContractCount(rs.getInt("contract_count"));
                    return item;
                }, ChannelTenantContext.tenantId()));
        return vo;
    }

    /** 到账未核销的条数：与 {@link #unallocated} 同一过滤条件，但不取明细 */
    public int unallocatedCount() {
        businessGuard.requirePermission("channel:receivable-plan:query");
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ("
                + " SELECT r.id, (r.amount - COALESCE((SELECT SUM(a.amount) FROM channel_receipt_allocation a"
                + "   WHERE a.receipt_id=r.id AND a.tenant_id=r.tenant_id AND a.deleted=0 AND a.status='active'),0)) unallocated"
                + " FROM channel_receipt r"
                + " LEFT JOIN channel_opportunity op ON op.id=r.opportunity_id AND op.tenant_id=r.tenant_id AND op.deleted=0"
                + " WHERE r.tenant_id=? AND r.deleted=0 AND r.status='confirmed' AND " + businessGuard.visibility("op", false)
                + " HAVING unallocated > 0) t", Long.class, ChannelTenantContext.tenantId());
        return count == null ? 0 : count.intValue();
    }

    /** 发票号待补的条数：与 {@link #invoiceNoMissing} 同一过滤条件，但不取明细 */
    public int invoiceNoMissingCount() {
        businessGuard.requirePermission("channel:receivable-plan:query");
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_invoice i"
                + " LEFT JOIN channel_opportunity op ON op.id=i.opportunity_id AND op.tenant_id=i.tenant_id AND op.deleted=0"
                + " WHERE i.tenant_id=? AND i.deleted=0 AND i.status='issued' AND i.invoice_no=?"
                + " AND " + businessGuard.visibility("op", false),
                Long.class, ChannelTenantContext.tenantId(), IMPORTED_INVOICE_NO);
        return count == null ? 0 : count.intValue();
    }

    /** 到账未核销：到账金额 − active 核销合计 > 0，按到账记录列出 */
    public List<ReceivableLedgerUnallocatedRespVO> unallocated(Long channelPartyId) {
        businessGuard.requirePermission("channel:receivable-plan:query");
        List<Object> args = new ArrayList<>();
        args.add(ChannelTenantContext.tenantId());
        StringBuilder sql = new StringBuilder("SELECT r.id, r.opportunity_id, op.name opportunity_name, r.amount, r.received_time,"
                + " (r.amount - COALESCE((SELECT SUM(a.amount) FROM channel_receipt_allocation a WHERE a.receipt_id=r.id"
                + " AND a.tenant_id=r.tenant_id AND a.deleted=0 AND a.status='active'),0)) unallocated,"
                // 还没核销时，财务最想知道「这单有没有可核的期次」：0 说明要先排应收计划
                + " (SELECT COUNT(*) FROM channel_receivable_plan p"
                + "   JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id AND c.deleted=0 AND c.kind='own'"
                + "   WHERE c.opportunity_id=r.opportunity_id AND p.tenant_id=r.tenant_id AND p.deleted=0"
                + "   AND p.status='active' AND p.amount > " + PLAN_SETTLED + ") open_plan_count"
                + " FROM channel_receipt r"
                + " LEFT JOIN channel_opportunity op ON op.id=r.opportunity_id AND op.tenant_id=r.tenant_id AND op.deleted=0"
                + " WHERE r.tenant_id=? AND r.deleted=0 AND r.status='confirmed' AND " + businessGuard.visibility("op", false));
        if (channelPartyId != null) {
            sql.append(" AND op.primary_channel_party_id=?");
            args.add(channelPartyId);
        }
        // 加上限：这两类是「记录列表」不是分页台账，防止一次性拉回来把页面拖住
        sql.append(" HAVING unallocated > 0 ORDER BY unallocated DESC LIMIT ").append(LEDGER_RECORD_LIMIT);
        List<ReceivableLedgerUnallocatedRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            ReceivableLedgerUnallocatedRespVO vo = new ReceivableLedgerUnallocatedRespVO();
            vo.setReceiptId(((Number) row.get("id")).longValue());
            vo.setOpportunityId(row.get("opportunity_id") == null ? null : ((Number) row.get("opportunity_id")).longValue());
            vo.setOpportunityName((String) row.get("opportunity_name"));
            vo.setAmount(decimal(row.get("amount")));
            vo.setUnallocated(decimal(row.get("unallocated")));
            vo.setReceivedTime(dateTime(row.get("received_time")));
            vo.setOpenPlanCount(intOf(row.get("open_plan_count")));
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
        StringBuilder sql = new StringBuilder("SELECT i.id, i.opportunity_id, op.name opportunity_name, i.amount, i.issued_date, i.lock_version,"
                + " ch.name channel_name, c.code contract_code"
                + " FROM channel_invoice i"
                + " LEFT JOIN channel_opportunity op ON op.id=i.opportunity_id AND op.tenant_id=i.tenant_id AND op.deleted=0"
                + " LEFT JOIN channel_party ch ON ch.id=op.primary_channel_party_id AND ch.tenant_id=op.tenant_id"
                + " LEFT JOIN channel_contract c ON c.id=i.contract_id AND c.tenant_id=i.tenant_id AND c.deleted=0"
                + " WHERE i.tenant_id=? AND i.deleted=0 AND i.status='issued' AND i.invoice_no=?"
                + " AND " + businessGuard.visibility("op", false));
        if (channelPartyId != null) {
            sql.append(" AND op.primary_channel_party_id=?");
            args.add(channelPartyId);
        }
        sql.append(" ORDER BY i.issued_date, i.id LIMIT ").append(LEDGER_RECORD_LIMIT);
        List<ReceivableLedgerInvoiceNoRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            ReceivableLedgerInvoiceNoRespVO vo = new ReceivableLedgerInvoiceNoRespVO();
            vo.setInvoiceId(((Number) row.get("id")).longValue());
            vo.setOpportunityId(row.get("opportunity_id") == null ? null : ((Number) row.get("opportunity_id")).longValue());
            vo.setOpportunityName((String) row.get("opportunity_name"));
            vo.setAmount(decimal(row.get("amount")));
            vo.setIssuedDate(row.get("issued_date") == null ? null : ((Date) row.get("issued_date")).toLocalDate());
            vo.setLockVersion(row.get("lock_version") == null ? null : ((Number) row.get("lock_version")).intValue());
            vo.setChannelName((String) row.get("channel_name"));
            vo.setContractCode((String) row.get("contract_code"));
            result.add(vo);
        }
        return result;
    }

    /** 该合同生效中的应收计划（开票前用来决定锁定哪一期） */
    public List<ReceivableLedgerInvoicePlanRespVO> invoicePlans(Long contractId) {
        businessGuard.requirePermission("channel:receivable-plan:query");
        // F-11：补 visibility，合同不属于当前用户可见范围时按未找到处理，避免用合同编号越权读期次金额。
        // 与 chaseDraft 同口径：合同需已签本方，且所属商机在数据可见范围内。
        Integer visible = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM channel_contract c"
                        + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                        + " WHERE c.id=? AND c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND " + SIGNED
                        + " AND " + businessGuard.visibility("op", false),
                Integer.class, contractId, ChannelTenantContext.tenantId());
        if (visible == null || visible == 0) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        // 跨单兼职防线：本单只是纯交付协助（DELIVERY_ONLY）则不得读期次金额
        Long opportunityId = jdbcTemplate.queryForObject(
                "SELECT opportunity_id FROM channel_contract WHERE id=? AND tenant_id=? AND deleted=0",
                Long.class, contractId, ChannelTenantContext.tenantId());
        if (opportunityId != null && accessContext.relation(opportunityId, businessGuard.actor())
                == com.company.sales.module.channel.service.permission.ChannelAccessContext.Relation.DELIVERY_ONLY) {
            throw exception(BUSINESS_ACCESS_DENIED);
        }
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

    /**
     * 单行「一键催办」草稿（只读，不落库）。
     *
     * <p>权限：与台账同口径（{@code channel:receivable-plan:query}），并追加
     * {@code businessGuard.visibility} 数据可见性；合同不属于当前用户可见范围时按未找到处理，
     * 避免用合同编号越权读取别的单子的金额与发票号。
     *
     * <p>金额取「到期未核销」的应收计划（PLAN_OVERDUE 同口径），发票号只取该合同已开票的真实票号，
     * 全部来自账本；话术只做拼装，是否发送由人确认。
     */
    public ReceivableLedgerChaseRespVO chaseDraft(Long contractId) {
        businessGuard.requirePermission("channel:receivable-plan:query");
        Long tenant = ChannelTenantContext.tenantId();
        List<Map<String, Object>> contracts = jdbcTemplate.queryForList(
                "SELECT c.id, c.opportunity_id, op.name opportunity_name, ch.name channel_name,"
                        + " op.primary_channel_party_id channel_party_id, c.code contract_code, c.signed_date,"
                        + " " + EFFECTIVE_AMOUNT + " contract_amount,"
                        + " " + CONTRACT_INVOICED + " invoiced,"
                        + " " + CONTRACT_RECEIVED + " received"
                        + " FROM channel_contract c"
                        + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                        + " LEFT JOIN channel_party ch ON ch.id=op.primary_channel_party_id AND ch.tenant_id=op.tenant_id"
                        + " WHERE c.id=? AND c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND " + SIGNED
                        + " AND " + businessGuard.visibility("op", false),
                contractId, tenant);
        if (contracts.isEmpty()) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        Map<String, Object> contract = contracts.get(0);
        Long opportunityId = ((Number) contract.get("opportunity_id")).longValue();
        Long channelPartyId = contract.get("channel_party_id") == null ? null : ((Number) contract.get("channel_party_id")).longValue();

        // 跨单兼职防线：本单只是纯交付协助（DELIVERY_ONLY）的人，不得读取金额与发票号。
        // 即便他账号上挂着商务/财务的全局能力，只要这一单没有商务或财务关系，就按无权限处理。
        if (accessContext.relation(opportunityId, businessGuard.actor())
                == com.company.sales.module.channel.service.permission.ChannelAccessContext.Relation.DELIVERY_ONLY) {
            throw exception(BUSINESS_ACCESS_DENIED);
        }

        ReceivableLedgerChaseRespVO draft = new ReceivableLedgerChaseRespVO();
        draft.setContractId(contractId);
        draft.setOpportunityId(opportunityId);
        draft.setOpportunityName((String) contract.get("opportunity_name"));
        draft.setChannelName((String) contract.get("channel_name"));
        draft.setContractCode((String) contract.get("contract_code"));
        java.time.LocalDate signedDate = toLocalDate(contract.get("signed_date"));
        if (signedDate != null) {
            draft.setSignedDays((int) ChronoUnit.DAYS.between(signedDate, LocalDate.now()));
        }
        // 催之前先心里有数：这份合同总共多少、已收多少、还差多少（与台账 / 财务指令同一口径）
        BigDecimal contractAmount = decimal(contract.get("contract_amount"));
        BigDecimal receivedSoFar = decimal(contract.get("received"));
        draft.setContractAmount(contractAmount);
        draft.setReceivedAmount(receivedSoFar);
        draft.setRemainingAmount(contractAmount.subtract(receivedSoFar).max(BigDecimal.ZERO));

        // 已到期且未核销的应收期次（本行要催的金额与天数）；未到期的不打扰
        List<Map<String, Object>> duePlans = jdbcTemplate.queryForList(
                "SELECT p.name, p.due_date, (p.amount - " + PLAN_SETTLED + ") outstanding"
                        + " FROM channel_receivable_plan p"
                        + " WHERE p.contract_id=? AND p.tenant_id=? AND p.deleted=0 AND p.status='active'"
                        + " AND " + PLAN_OVERDUE
                        + " ORDER BY p.due_date, p.installment_no, p.id",
                contractId, tenant);
        BigDecimal amount = BigDecimal.ZERO;
        List<String> installments = new ArrayList<>();
        LocalDate earliestDue = null;
        for (Map<String, Object> plan : duePlans) {
            BigDecimal outstanding = decimal(plan.get("outstanding"));
            if (outstanding.signum() <= 0) {
                continue;
            }
            amount = amount.add(outstanding);
            if (plan.get("name") != null) {
                installments.add((String) plan.get("name"));
            }
            LocalDate due = toLocalDate(plan.get("due_date"));
            if (due != null && (earliestDue == null || due.isBefore(earliestDue))) {
                earliestDue = due;
            }
        }

        // 没有到期计划时退回「已开票未收」，金额取开票未收；连票都没开就提示先开票
        if (amount.signum() <= 0) {
            BigDecimal invoiced = decimal(contract.get("invoiced"));
            BigDecimal invoicedUnreceived = invoiced.subtract(receivedSoFar);
            if (invoicedUnreceived.signum() > 0) {
                draft.setKind("arrears");
                draft.setAmount(invoicedUnreceived);
                draft.setInstallments(List.of());
                // 开票未收也要说清拖了多久：取该合同最早一张未收齐发票的开票日
                java.time.LocalDate firstInvoiceDate = jdbcTemplate.queryForObject(
                        "SELECT MIN(i.issued_date) FROM channel_invoice i"
                                + " WHERE i.contract_id=? AND i.tenant_id=? AND i.deleted=0 AND i.status='issued'"
                                + " AND i.issued_date IS NOT NULL",
                        java.time.LocalDate.class, contractId, tenant);
                if (firstInvoiceDate != null) {
                    draft.setEarliestDue(firstInvoiceDate);
                    draft.setOverdueDays((int) ChronoUnit.DAYS.between(firstInvoiceDate, LocalDate.now()));
                }
            } else {
                draft.setKind("signed_not_invoiced");
                draft.setAmount(contractAmount.subtract(invoiced));
                draft.setInstallments(List.of());
            }
        } else {
            draft.setAmount(amount);
            draft.setInstallments(installments);
            draft.setEarliestDue(earliestDue);
            draft.setOverdueDays(earliestDue == null ? null
                    : (int) ChronoUnit.DAYS.between(earliestDue, LocalDate.now()));
            draft.setKind(earliestDue != null && earliestDue.isBefore(LocalDate.now()) ? "overdue" : "due_soon");
        }

        // 已开票的真实发票号（未作废），只取本合同的
        List<String> invoiceNos = jdbcTemplate.queryForList(
                "SELECT DISTINCT i.invoice_no FROM channel_invoice i"
                        + " WHERE i.contract_id=? AND i.tenant_id=? AND i.deleted=0 AND i.status='issued'"
                        + " AND i.invoice_no IS NOT NULL AND i.invoice_no<>?",
                String.class, contractId, tenant, IMPORTED_INVOICE_NO);
        draft.setInvoiceNos(invoiceNos);

        if (channelPartyId != null) {
            // 还款承诺属敏感账目：只有具备 channel:debt:query 的人才带出「上次承诺日」，否则整段跳过
            if (businessGuard.hasPermission("channel:debt:query")) {
                List<Map<String, Object>> promises = jdbcTemplate.queryForList(
                        "SELECT pr.promised_date FROM channel_debt_promise pr"
                                + " WHERE pr.channel_party_id=? AND pr.tenant_id=? AND pr.deleted=0"
                                + " AND pr.status IN ('open','partial') ORDER BY pr.promised_date DESC LIMIT 1",
                        channelPartyId, tenant);
                if (!promises.isEmpty()) {
                    draft.setLastPromiseDate(toLocalDate(promises.get(0).get("promised_date")));
                }
            }
        }
        // 最近一次催款沟通距今天数：按「这一单」算（催款日志或跟进取最新）。
        // 原来按渠道算，别的项目催过也会算进来，催话术会误说「上次催过」。直客没有渠道也算得出。
        // 催款记录属敏感账目：与「上次承诺」同一道闸门，只有具备 channel:debt:query 才带出。
        List<Map<String, Object>> logs = businessGuard.hasPermission("channel:debt:query") ? jdbcTemplate.queryForList(
                "SELECT GREATEST("
                        + " COALESCE((SELECT MAX(cl.log_date) FROM channel_collection_log cl"
                        + "   WHERE cl.opportunity_id=? AND cl.tenant_id=? AND cl.deleted=0), '1970-01-01'),"
                        + " COALESCE((SELECT DATE(MAX(f.occurred_time)) FROM channel_follow_up f"
                        + "   WHERE f.opportunity_id=? AND f.tenant_id=? AND f.deleted=0), '1970-01-01')"
                        + " ) last_date",
                opportunityId, tenant, opportunityId, tenant) : List.of();
        LocalDate lastLog = logs.isEmpty() ? null : toLocalDate(logs.get(0).get("last_date"));
        if (lastLog != null && lastLog.getYear() > 1970) {
            draft.setDaysSinceLastLog((int) Math.max(0, ChronoUnit.DAYS.between(lastLog, LocalDate.now())));
        }

        // 对接人：渠道主联系人
        if (channelPartyId != null) {
            List<Map<String, Object>> contacts = jdbcTemplate.queryForList(
                    "SELECT pc.name, pc.phone FROM channel_party_contact pc"
                            + " WHERE pc.party_id=? AND pc.tenant_id=? AND pc.deleted=0"
                            + " ORDER BY pc.is_primary DESC, pc.id LIMIT 1",
                    channelPartyId, tenant);
            if (!contacts.isEmpty()) {
                draft.setContactName((String) contacts.get(0).get("name"));
                draft.setContactPhone((String) contacts.get(0).get("phone"));
            }
        }

        draft.setText(ChannelChaseDraftText.text(draft));
        return draft;
    }

    /**
     * 按商机生成催办草稿：取该商机「最新一份已签本方合同」再走 {@link #chaseDraft}。
     *
     * <p>手机端商机详情与工作台待办只拿得到商机编号，不该再让前端多查一次合同。
     * 可见性仍然交给 {@link #chaseDraft} 里的 {@code visibility} 判定，不在这里放松。
     */
    public ReceivableLedgerChaseRespVO chaseDraftByOpportunity(Long opportunityId) {
        businessGuard.requirePermission("channel:receivable-plan:query");
        List<Long> contractIds = jdbcTemplate.queryForList(
                "SELECT c.id FROM channel_contract c"
                        + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                        + " WHERE c.opportunity_id=? AND c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND " + SIGNED
                        + " AND " + businessGuard.visibility("op", false)
                        + " ORDER BY c.signed_date DESC, c.id DESC LIMIT 1",
                Long.class, opportunityId, ChannelTenantContext.tenantId());
        if (contractIds.isEmpty()) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        return chaseDraft(contractIds.get(0));
    }

    private static LocalDate toLocalDate(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Date d) {
            return d.toLocalDate();
        }
        if (value instanceof LocalDate d) {
            return d;
        }
        return LocalDate.parse(value.toString().substring(0, 10));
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
        vo.setContractCode((String) row.get("contract_code"));
        vo.setContactName((String) row.get("contact_name"));
        vo.setContactPhone((String) row.get("contact_phone"));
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
            vo.setStuckSince(toLocalDate(row.get("earliest_due")));
        } else if (vo.getInvoicedUnreceived().signum() > 0) {
            vo.setStuckWhere("invoiced_not_received");
            vo.setNextAction("receipt");
            vo.setStuckDays(days(row.get("first_invoice_date")));
            vo.setStuckSince(toLocalDate(row.get("first_invoice_date")));
        } else if (vo.getUninvoiced().signum() > 0) {
            vo.setStuckWhere("signed_not_invoiced");
            vo.setNextAction("invoice");
            vo.setStuckDays(days(row.get("signed_date")));
            vo.setStuckSince(toLocalDate(row.get("signed_date")));
        } else {
            vo.setStuckWhere("settled");
        }
        // 两件事撞在一起时先催哪个：按「从哪天算起」发生先后取第一个，状态列不再一格里挤三条
        LocalDate earliestDue = toLocalDate(row.get("earliest_due"));
        LocalDate invoiceDate = toLocalDate(row.get("first_invoice_date"));
        LocalDate signedDate = toLocalDate(row.get("signed_date"));
        java.util.LinkedHashMap<String, LocalDate> order = new java.util.LinkedHashMap<>();
        if (vo.getOverdue().signum() > 0 && earliestDue != null) {
            order.put("overdue", earliestDue);
        } else if (vo.getOverdue().signum() == 0 && earliestDue != null && !earliestDue.isBefore(LocalDate.now())) {
            // 还没到期的最近一期：不算逾期，但快到期时也该先看一眼
            order.put("due_soon", earliestDue);
        }
        if (vo.getInvoicedUnreceived().signum() > 0 && invoiceDate != null) {
            order.put("invoiced_not_received", invoiceDate);
        }
        if (vo.getUninvoiced().signum() > 0 && signedDate != null) {
            order.put("signed_not_invoiced", signedDate);
        }
        order.entrySet().stream().min(java.util.Map.Entry.comparingByValue()).ifPresent(first -> {
            vo.setPrimaryAction(first.getKey());
            vo.setPrimarySince(first.getValue());
        });

        // 从没催过（哨兵 1970）要显示成空，不能显示成「两万天前催过」
        LocalDate lastTouch = toLocalDate(row.get("last_touch"));
        if (lastTouch != null && lastTouch.getYear() > 1970) {
            vo.setDaysSinceLastTouch((int) Math.max(0, ChronoUnit.DAYS.between(lastTouch, LocalDate.now())));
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
