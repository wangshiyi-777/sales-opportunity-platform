package com.company.sales.module.channel.service.payable;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.payable.vo.PayableRespVO;
import com.company.sales.module.channel.controller.admin.payable.vo.PayableSaveReqVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.PLAN_SETTLED;

/**
 * 背靠背应付：外包/供应商应付款，与对应项目收款关联，回款后提醒付款。
 */
@Service
public class ChannelPayableService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public List<PayableRespVO> list(String status) {
        businessGuard.requirePermission("channel:payable:query");
        businessGuard.requirePermission("channel:finance:cost-accounting");
        return listVisible().stream().filter(row ->
                status == null || status.isBlank() || status.equals(row.getStatus())).map(this::withLinkWarning).toList();
    }

    /**
     * 待付应付关联了「已经收清的应收期次」时给一句提示。
     *
     * <p>「关联收款期次」就是背靠背条件：那一期到账了才付这笔。期次早收清了，条件其实早就成立，
     * 但这笔应付还挂着待付——多半是「回款够了没人去点付款」，也可能是当年挂错了期次。
     * 确认付款本来就会校验资金，这里只提醒，不拦人。
     */
    private PayableRespVO withLinkWarning(PayableRespVO row) {
        Long planId = row.getLinkedReceivablePlanId();
        if (planId == null || !"open".equals(row.getStatus())) {
            return row;
        }
        BigDecimal outstanding = jdbcTemplate.queryForList("SELECT GREATEST(p.amount - " + PLAN_SETTLED + ", 0)"
                        + " FROM channel_receivable_plan p JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id"
                        + " AND c.deleted=0 AND c.kind='own'"
                        + " WHERE p.id=? AND p.tenant_id=? AND p.deleted=0 AND p.status='active'",
                BigDecimal.class, planId, ChannelTenantContext.tenantId()).stream().findFirst().orElse(null);
        if (outstanding != null && outstanding.signum() == 0) {
            row.setLinkWarning("关联的第 " + jdbcTemplate.query("SELECT installment_no FROM channel_receivable_plan"
                            + " WHERE id=? AND tenant_id=? AND deleted=0", (rs, i) -> rs.getInt(1),
                    planId, ChannelTenantContext.tenantId()).stream().findFirst().orElse(0)
                    + " 期已经收清，付款条件早成立，可以安排付款");
        }
        return row;
    }

    public List<PayableRespVO> due() {
        return list("open").stream().filter(row -> Boolean.TRUE.equals(row.getCashSufficient())).toList();
    }

    /** 提醒扫描与应付台账使用同一瀑布分配顺序。 */
    public Set<Long> payableIdsForReminders() {
        return listVisible().stream().filter(row -> Boolean.TRUE.equals(row.getCashSufficient()))
                .map(PayableRespVO::getId).collect(Collectors.toSet());
    }

    private List<PayableRespVO> listVisible() {
        String sql = "SELECT p.*, op.name AS opportunity_name, c.name AS contract_name FROM channel_payable p"
                + " JOIN channel_opportunity op ON op.id=p.opportunity_id AND op.tenant_id=p.tenant_id AND op.deleted=0"
                + " LEFT JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id AND c.deleted=0"
                + " WHERE p.tenant_id=? AND p.deleted=0 AND " + businessGuard.visibility("op", false)
                + " ORDER BY p.status='paid', p.due_date IS NULL, p.due_date, p.id";
        List<PayableRespVO> result = new ArrayList<>();
        Map<Long, BigDecimal> received = new LinkedHashMap<>();
        Map<Long, BigDecimal> runningPools = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql, ChannelTenantContext.tenantId())) {
            PayableRespVO payable = payable(row);
            Long opportunityId = payable.getOpportunityId();
            BigDecimal incoming = received.computeIfAbsent(opportunityId, this::allocatedCash);
            BigDecimal remaining = runningPools.computeIfAbsent(opportunityId, id -> incoming.subtract(paidCash(id, null)));
            payable.setReceivedAmount(incoming);
            boolean conditionMet = conditionMet(payable.getLinkedReceivablePlanId());
            payable.setConditionMet(conditionMet);
            payable.setAvailableCashPool(remaining);
            boolean open = "open".equals(payable.getStatus());
            boolean sufficient = open && conditionMet && remaining.compareTo(payable.getAmount()) >= 0;
            payable.setCashSufficient(sufficient);
            payable.setCovered(sufficient);
            payable.setCashShortfall(open ? payable.getAmount().subtract(remaining).max(BigDecimal.ZERO) : BigDecimal.ZERO);
            if (sufficient) {
                runningPools.put(opportunityId, remaining.subtract(payable.getAmount()));
            }
            result.add(payable);
        }
        return result;
    }

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long create(PayableSaveReqVO request) {
        businessGuard.requirePermission("channel:payable:create");
        businessGuard.requirePermission("channel:finance:cost-accounting");
        businessGuard.lockOpportunityForFinance(request.getOpportunityId());
        validate(request, null);
        String actor = businessGuard.actor().toString();
        String status = normalizeStatus(request.getStatus());
        if ("paid".equals(status)) {
            requireCondition(request.getLinkedReceivablePlanId());
            requireAvailableCash(request.getOpportunityId(), null, request.getAmount(), request.getAllowAdvanceFunding());
        }
        // 四期（D-6）：登记幂等。同一次录入重复提交（双击 / 重试）用同一个 requestKey，
        // 唯一键 (tenant_id, request_key) 挡住第二笔；命中已有记录时直接返回它。
        String requestKey = StrUtil.isNotBlank(request.getRequestKey())
                ? request.getRequestKey()
                : "payable-" + java.util.UUID.randomUUID();
        List<Long> existing = jdbcTemplate.queryForList(
                "SELECT id FROM channel_payable WHERE tenant_id=? AND request_key=? AND deleted=0",
                Long.class, ChannelTenantContext.tenantId(), requestKey);
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        Long id;
        try {
            id = com.company.sales.module.channel.util.ChannelJdbc.insertReturningId(jdbcTemplate,
                    "INSERT INTO channel_payable(opportunity_id,contract_id,payee,amount,due_date,status,paid_date,remark,"
                            + "request_key,creator,updater,tenant_id) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
                    request.getOpportunityId(), request.getContractId(), StrUtil.maxLength(request.getPayee().trim(), 190),
                    request.getAmount(), toDate(request.getDueDate()), status, toDate(paidDate(request, status)),
                    StrUtil.maxLength(StrUtil.trimToNull(request.getRemark()), 490), requestKey,
                    actor, actor, ChannelTenantContext.tenantId());
        } catch (org.springframework.dao.DuplicateKeyException duplicate) {
            // 并发下后到的那笔：按幂等返回已存在的记录
            List<Long> again = jdbcTemplate.queryForList(
                    "SELECT id FROM channel_payable WHERE tenant_id=? AND request_key=? AND deleted=0",
                    Long.class, ChannelTenantContext.tenantId(), requestKey);
            if (!again.isEmpty()) {
                return again.get(0);
            }
            throw duplicate;
        }
        businessGuard.record(request.getOpportunityId(), "payable", id, "create",
                null, Map.of("amount", request.getAmount(), "status", status), "登记应付");
        writeFinancialDetails(id, request);
        return id;
    }

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void update(PayableSaveReqVO request) {
        businessGuard.requirePermission("channel:payable:update");
        businessGuard.requirePermission("channel:finance:cost-accounting");
        PayableRespVO before = find(request.getId());
        Long requestedOpportunity = request.getOpportunityId();
        Long originalOpportunity = before.getOpportunityId();
        if (!Objects.equals(originalOpportunity, requestedOpportunity)) {
            businessGuard.lockOpportunityForFinance(Math.min(originalOpportunity, requestedOpportunity));
            businessGuard.lockOpportunityForFinance(Math.max(originalOpportunity, requestedOpportunity));
        } else {
            businessGuard.lockOpportunityForFinance(originalOpportunity);
        }
        PayableRespVO current = find(request.getId());
        if (!Objects.equals(originalOpportunity, current.getOpportunityId())) {
            throw exception(INVALID_REFERENCE);
        }
        // R5-07 / P2-6：先比版本（两个前端入口都必须带 lock_version），版本过期统一提示，再判已付款等其它约束。
        // 这样并发编辑时先报「已被他人修改」，不会被「已付款」等后续提示掩盖真正原因。
        if (request.getLockVersion() == null) {
            throw new ServiceException(com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION.getCode(),
                    "缺少数据版本号，请刷新页面后重试");
        }
        int currentVersion = current.getLockVersion() == null ? 0 : current.getLockVersion();
        if (request.getLockVersion() != currentVersion) {
            throw new ServiceException(com.company.sales.module.channel.enums.ErrorCodeConstants.VERSION_CONFLICT.getCode(),
                    "这笔应付已被他人修改，请刷新后重试");
        }
        // 四期（D-6）：已付款的应付，金额、商机、付款状态都不允许再改（否则资金池和成本口径会失真）
        if ("paid".equals(normalizeStatus(current.getStatus()))) {
            boolean amountChanged = request.getAmount().compareTo(current.getAmount()) != 0;
            boolean opportunityChanged = !Objects.equals(originalOpportunity, request.getOpportunityId());
            boolean statusChanged = !"paid".equals(normalizeStatus(request.getStatus()));
            if (amountChanged || opportunityChanged || statusChanged) {
                throw new ServiceException(com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                        "这笔应付已付款，金额 / 所属商机 / 付款状态不能再改；如需调整请先冲销");
            }
        }
        validate(request, current);
        String status = normalizeStatus(request.getStatus());
        boolean newCashOutflow = !"paid".equals(current.getStatus())
                || !Objects.equals(originalOpportunity, requestedOpportunity)
                || request.getAmount().compareTo(current.getAmount()) > 0;
        if ("paid".equals(status) && (newCashOutflow
                || !Objects.equals(current.getLinkedReceivablePlanId(), request.getLinkedReceivablePlanId()))) {
            requireCondition(request.getLinkedReceivablePlanId());
            requireAvailableCash(requestedOpportunity, request.getId(), request.getAmount(), request.getAllowAdvanceFunding());
        }
        int nextVersion = currentVersion + 1;
        int updated = jdbcTemplate.update("UPDATE channel_payable SET opportunity_id=?,contract_id=?,payee=?,amount=?,due_date=?,"
                        + "status=?,paid_date=?,remark=?,updater=?,lock_version=? WHERE id=? AND tenant_id=? AND deleted=0"
                        + " AND lock_version=?",
                requestedOpportunity, request.getContractId(), StrUtil.maxLength(request.getPayee().trim(), 190),
                request.getAmount(), toDate(request.getDueDate()), status, toDate(paidDate(request, status)),
                StrUtil.maxLength(StrUtil.trimToNull(request.getRemark()), 490), businessGuard.actor().toString(),
                nextVersion, request.getId(), ChannelTenantContext.tenantId(), currentVersion);
        if (updated != 1) {
            throw new ServiceException(com.company.sales.module.channel.enums.ErrorCodeConstants.VERSION_CONFLICT.getCode(),
                    "这笔应付已被他人修改，请刷新后重试");
        }
        businessGuard.record(requestedOpportunity, "payable", request.getId(), "update",
                Map.of("amount", current.getAmount(), "status", current.getStatus()),
                Map.of("amount", request.getAmount(), "status", status), "修改应付");
        writeFinancialDetails(request.getId(), request);
    }

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void confirmPay(Long id, boolean allowAdvanceFunding) {
        businessGuard.requirePermission("channel:payable:update");
        businessGuard.requirePermission("channel:finance:cost-accounting");
        Long opportunityId = find(id).getOpportunityId();
        businessGuard.lockOpportunityForFinance(opportunityId);
        PayableRespVO payable = find(id);
        if (!Objects.equals(opportunityId, payable.getOpportunityId())) {
            throw exception(INVALID_REFERENCE);
        }
        if ("paid".equals(payable.getStatus())) {
            return;
        }
        requireCondition(payable.getLinkedReceivablePlanId());
        requireAvailableCash(opportunityId, null, payable.getAmount(), allowAdvanceFunding);
        jdbcTemplate.update("UPDATE channel_payable SET status='paid', paid_date=CURRENT_DATE, updater=?,"
                        + " lock_version=lock_version+1 WHERE id=? AND tenant_id=? AND deleted=0",
                businessGuard.actor().toString(), id, ChannelTenantContext.tenantId());
        businessGuard.record(opportunityId, "payable", id, "confirm_pay",
                null, Map.of("amount", payable.getAmount()), "确认应付已付");
    }

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void delete(Long id) {
        businessGuard.requirePermission("channel:payable:delete");
        businessGuard.requirePermission("channel:finance:cost-accounting");
        PayableRespVO before = find(id);
        Long opportunityId = before.getOpportunityId();
        businessGuard.lockOpportunityForFinance(opportunityId);
        // 四期（D-6）：已付款的应付删掉后，资金池会凭空变多。已付只能冲销，不能删。
        if ("paid".equals(normalizeStatus(before.getStatus()))) {
            throw new ServiceException(com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                    "这笔应付已付款，不能删除；如需撤回请走冲销");
        }
        int updated = jdbcTemplate.update("UPDATE channel_payable SET deleted=1,updater=?"
                        + " WHERE id=? AND opportunity_id=? AND tenant_id=? AND deleted=0",
                businessGuard.actor().toString(), id, opportunityId, ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
        businessGuard.record(opportunityId, "payable", id, "delete",
                Map.of("amount", before.getAmount(), "status", before.getStatus()), null, "删除应付");
    }

    private PayableRespVO find(Long id) {
        return jdbcTemplate.queryForList("SELECT * FROM channel_payable WHERE id=? AND tenant_id=? AND deleted=0",
                        id, ChannelTenantContext.tenantId()).stream().findFirst()
                .map(ChannelPayableService::payable).orElseThrow(() -> exception(INVALID_REFERENCE));
    }

    private BigDecimal allocatedCash(Long opportunityId) {
        return businessGuard.availableCash(opportunityId);
    }

    private BigDecimal paidCash(Long opportunityId, Long excludedPayableId) {
        if (excludedPayableId == null) {
            return businessGuard.paidPayable(opportunityId);
        }
        return jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_payable"
                        + " WHERE opportunity_id=? AND tenant_id=? AND deleted=0 AND status='paid'"
                        + " AND id<>?", BigDecimal.class,
                opportunityId, ChannelTenantContext.tenantId(), excludedPayableId);
    }

    private void requireAvailableCash(Long opportunityId, Long excludedPayableId, BigDecimal amount, Boolean advance) {
        if (Boolean.TRUE.equals(advance)) {
            businessGuard.requirePermission("channel:finance:secret");
            return;
        }
        BigDecimal available = allocatedCash(opportunityId).subtract(paidCash(opportunityId, excludedPayableId));
        if (available.compareTo(amount) < 0) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "已核销回款的可用资金不足，无法确认付款");
        }
    }

    private boolean conditionMet(Long planId) {
        if (planId == null) {
            return true;
        }
        BigDecimal received = jdbcTemplate.queryForList("SELECT " + com.company.sales.module.channel.service.amount.ChannelAmountSql.PLAN_ALLOCATED
                        + " FROM channel_receivable_plan p WHERE p.id=? AND p.tenant_id=? AND p.deleted=0 AND p.status='active'",
                BigDecimal.class, planId, ChannelTenantContext.tenantId()).stream().findFirst().orElse(BigDecimal.ZERO);
        return received.signum() > 0;
    }

    private void requireCondition(Long planId) {
        if (!conditionMet(planId)) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "关联收款期次尚未核销到账");
        }
    }

    private void writeFinancialDetails(Long id, PayableSaveReqVO request) {
        jdbcTemplate.update("UPDATE channel_payable SET linked_receivable_plan_id=?, cost_category=?, input_invoice_status=?,"
                        + " input_tax_rate=?,input_invoice_no=?,file_ids=? WHERE id=? AND tenant_id=? AND deleted=0",
                request.getLinkedReceivablePlanId(), request.getCostCategory(), request.getInputInvoiceStatus(),
                request.getInputTaxRate(), request.getInputInvoiceNo(), request.getFileIds(), id, ChannelTenantContext.tenantId());
    }

    private void validate(PayableSaveReqVO request, PayableRespVO old) {
        request.setCostCategory(request.getCostCategory() == null ? old == null ? "outsource" : old.getCostCategory() : request.getCostCategory());
        request.setInputInvoiceStatus(request.getInputInvoiceStatus() == null ? old == null ? "none" : old.getInputInvoiceStatus() : request.getInputInvoiceStatus());
        if (!Set.of("outsource","purchase","other").contains(request.getCostCategory())
                || !Set.of("none","pending","received").contains(request.getInputInvoiceStatus())) {
            throw exception(INVALID_CONFIGURATION);
        }
        if (request.getInputTaxRate() != null && (request.getInputTaxRate().signum() < 0
                || request.getInputTaxRate().compareTo(new BigDecimal("100")) > 0)) {
            throw exception(INVALID_CONFIGURATION);
        }
        // 四期（B-11）：应付金额必须大于 0 且最多两位小数（原来允许 0，成本池会被 0 元条目占位）
        businessGuard.amount(request.getAmount(), true);
        businessGuard.attachments(request.getFileIds(), old == null ? null : old.getFileIds());
        if (request.getLinkedReceivablePlanId() != null) {
            Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_receivable_plan p JOIN channel_contract c"
                            + " ON c.id=p.contract_id AND c.tenant_id=p.tenant_id AND c.deleted=0 AND c.kind='own'"
                            + " WHERE p.id=? AND p.tenant_id=? AND p.deleted=0 AND p.status='active' AND c.opportunity_id=?"
                            + " AND (? IS NULL OR c.id=?)", Long.class, request.getLinkedReceivablePlanId(), ChannelTenantContext.tenantId(),
                    request.getOpportunityId(), request.getContractId(), request.getContractId());
            if (count == null || count != 1) {
                throw exception(INVALID_REFERENCE);
            }
        }

        businessGuard.amount(request.getAmount(), false);
        if (request.getContractId() != null) {
            Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_contract WHERE id=? AND opportunity_id=?"
                            + " AND tenant_id=? AND deleted=0",
                    Integer.class, request.getContractId(), request.getOpportunityId(), ChannelTenantContext.tenantId());
            if (count == null || count == 0) {
                throw exception(INVALID_REFERENCE);
            }
        }
    }

    private static String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return "open";
        }
        if (!List.of("open", "paid").contains(status)) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "状态只能是待付或已付");
        }
        return status;
    }

    private static LocalDate paidDate(PayableSaveReqVO request, String status) {
        if (!"paid".equals(status)) {
            return null;
        }
        return request.getPaidDate() == null ? LocalDate.now() : request.getPaidDate();
    }

    private static PayableRespVO payable(Map<String, Object> row) {
        PayableRespVO vo = new PayableRespVO();
        vo.setId(((Number) row.get("id")).longValue());
        vo.setOpportunityId(((Number) row.get("opportunity_id")).longValue());
        vo.setOpportunityName((String) row.get("opportunity_name"));
        vo.setContractId(row.get("contract_id") == null ? null : ((Number) row.get("contract_id")).longValue());
        vo.setContractName((String) row.get("contract_name"));
        vo.setPayee((String) row.get("payee"));
        Number planId = (Number) row.get("linked_receivable_plan_id");
        vo.setLinkedReceivablePlanId(planId == null ? null : planId.longValue());
        vo.setCostCategory((String) row.get("cost_category"));
        vo.setInputInvoiceStatus((String) row.get("input_invoice_status"));
        vo.setInputTaxRate((BigDecimal) row.get("input_tax_rate"));
        vo.setInputInvoiceNo((String) row.get("input_invoice_no"));
        vo.setFileIds((String) row.get("file_ids"));
        vo.setAmount(decimal(row.get("amount")));
        vo.setDueDate(toLocalDate(row.get("due_date")));
        vo.setStatus((String) row.get("status"));
        vo.setPaidDate(toLocalDate(row.get("paid_date")));
        vo.setRemark((String) row.get("remark"));
        Number version = (Number) row.get("lock_version");
        vo.setLockVersion(version == null ? 0 : version.intValue());
        return vo;
    }

    private static Date toDate(LocalDate date) {
        return date == null ? null : Date.valueOf(date);
    }

    private static LocalDate toLocalDate(Object value) {
        if (value instanceof Date date) {
            return date.toLocalDate();
        }
        if (value instanceof LocalDate local) {
            return local;
        }
        return null;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }
}
