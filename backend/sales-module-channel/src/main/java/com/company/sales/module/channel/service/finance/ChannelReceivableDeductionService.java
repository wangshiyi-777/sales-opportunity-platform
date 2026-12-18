package com.company.sales.module.channel.service.finance;

import com.company.sales.module.channel.dal.dataobject.receivableplan.ReceivablePlanDO;
import com.company.sales.module.channel.dal.mysql.receivableplan.ReceivablePlanMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

@Service
public class ChannelReceivableDeductionService {

    public record ApplyRequest(@NotNull Long receivablePlanId, @NotBlank String deductionType, @NotNull BigDecimal amount,
                               @NotBlank @Size(max = 500) String reason, @NotBlank String fileIds,
                               @NotBlank @Size(max = 100) String requestKey) {}

    public record DecisionRequest(@NotNull Long id, @Size(max = 500) String reason) {}

    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private ReceivablePlanMapper planMapper;
    @Resource private JdbcTemplate jdbcTemplate;

    public List<Map<String, Object>> list(Long planId) {
        businessGuard.requirePermission("channel:finance:contract");
        Long opportunityId = opportunityId(planId);
        businessGuard.requireOpportunity(opportunityId, false);
        return jdbcTemplate.queryForList("SELECT id, deduction_type deductionType, amount, reason, status, file_ids fileIds,"
                        + " create_time createTime, approved_by approvedBy, approved_time approvedTime,"
                        + " reject_reason rejectReason, reversal_reason reversalReason"
                        + " FROM channel_receivable_deduction WHERE receivable_plan_id=? AND tenant_id=? AND deleted=0 ORDER BY id DESC", planId, tenant());
    }

    /**
     * 总控待审批列表（三期：手机端「待我拍板」用）。
     *
     * <p>不论金额大小都需总控确认（方案 §0.4），所以这里只对 secret 开放。
     */
    public List<Map<String, Object>> pendingApprovals() {
        businessGuard.requirePermission("channel:finance:secret");
        return jdbcTemplate.queryForList(
                "SELECT d.id, d.deduction_type deductionType, d.amount, d.reason, d.create_time createTime,"
                        + " op.name opportunityName, c.name contractName"
                        + " FROM channel_receivable_deduction d"
                        + " JOIN channel_contract c ON c.id=d.contract_id AND c.tenant_id=d.tenant_id AND c.deleted=0"
                        + " JOIN channel_opportunity op ON op.id=d.opportunity_id AND op.tenant_id=d.tenant_id AND op.deleted=0"
                        + " WHERE d.tenant_id=? AND d.deleted=0 AND d.status='pending_approval'"
                        + " ORDER BY d.create_time, d.id", tenant());
    }

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long apply(ApplyRequest request) {
        businessGuard.requirePermission("channel:finance:cost-accounting");
        businessGuard.amount(request.amount(), true);
        if (!Set.of("bank_fee", "settlement_cut").contains(request.deductionType())) {
            throw exception(INVALID_CONFIGURATION);
        }
        Long opportunityId = opportunityId(request.receivablePlanId());
        ReceivablePlanDO plan = lockPlan(request.receivablePlanId(), opportunityId);
        var existing = byRequestKey(request.requestKey());
        if (!existing.isEmpty()) {
            var row = existing.getFirst();
            if (((Number) row.get("receivable_plan_id")).longValue() != request.receivablePlanId()
                    || !request.deductionType().equals(row.get("deduction_type"))
                    || request.amount().compareTo((BigDecimal) row.get("amount")) != 0) {
                throw exception(IDEMPOTENCY_CONFLICT);
            }
            return ((Number) row.get("id")).longValue();
        }
        businessGuard.attachments(request.fileIds());
        if (com.company.sales.framework.common.util.json.JsonUtils.parseObject(request.fileIds(), List.class).isEmpty()) {
            throw exception(CONFIRMATION_REQUIRED);
        }
        String actor = businessGuard.actor().toString();
        try {
            return com.company.sales.module.channel.util.ChannelJdbc.insertReturningId(jdbcTemplate,
                    "INSERT INTO channel_receivable_deduction (opportunity_id,contract_id,receivable_plan_id,"
                            + " deduction_type,amount,reason,file_ids,request_key,creator,updater,tenant_id) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                    opportunityId, plan.getContractId(), plan.getId(), request.deductionType(), request.amount(),
                    request.reason().trim(), request.fileIds(), request.requestKey(), actor, actor, tenant());
        } catch (DuplicateKeyException error) {
            throw exception(IDEMPOTENCY_CONFLICT);
        }
    }

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void decide(String action, DecisionRequest request) {
        businessGuard.requirePermission("channel:finance:secret");
        var before = require(request.id(), false);
        Long opportunityId = ((Number) before.get("opportunity_id")).longValue();
        Long planId = ((Number) before.get("receivable_plan_id")).longValue();
        ReceivablePlanDO plan = lockPlan(planId, opportunityId);
        var row = require(request.id(), true);
        String status = (String) row.get("status");
        String target = switch (action) {
            case "approve" -> "approved";
            case "reject" -> "rejected";
            case "reverse" -> "reversed";
            default -> throw exception(INVALID_STATE);
        };
        if (target.equals(status)) {
            return;
        }
        if (!(("reverse".equals(action) ? "approved" : "pending_approval").equals(status))) {
            throw exception(INVALID_STATE);
        }
        Long actor = businessGuard.actor();
        if ("approve".equals(action)) {
            BigDecimal settled = businessGuard.allocated("receivable_plan_id", planId).add(businessGuard.deducted(planId))
                    .add((BigDecimal) row.get("amount"));
            if (settled.compareTo(plan.getAmount()) > 0) {
                throw exception(INVALID_AMOUNT);
            }
            jdbcTemplate.update("UPDATE channel_receivable_deduction SET status='approved',approved_by=?,approved_time=NOW(),updater=?"
                    + " WHERE id=? AND tenant_id=?", actor, actor.toString(), request.id(), tenant());
            if (settled.compareTo(plan.getAmount()) == 0) {
                businessGuard.settleCollectionTasks(opportunityId, planId, true);
            }
        } else {
            if (request.reason() == null || request.reason().isBlank()) {
                throw exception(CONFIRMATION_REQUIRED);
            }
            String reasonColumn = "reverse".equals(action) ? "reversal_reason" : "reject_reason";
            jdbcTemplate.update("UPDATE channel_receivable_deduction SET status=?," + reasonColumn + "=?,updater=?"
                    + " WHERE id=? AND tenant_id=?", target, request.reason().trim(), actor.toString(), request.id(), tenant());
            if ("reverse".equals(action)) {
                businessGuard.settleCollectionTasks(opportunityId, planId, false);
            }
        }
        businessGuard.record(opportunityId, "receivable_deduction", request.id(), action, Map.of("status", status),
                Map.of("status", target), "处理应收平账申请");
    }

    private List<Map<String, Object>> byRequestKey(String key) {
        return jdbcTemplate.queryForList("SELECT id, receivable_plan_id, deduction_type,amount FROM channel_receivable_deduction"
                + " WHERE tenant_id=? AND request_key=? AND deleted=0", tenant(), key);
    }

    private Map<String, Object> require(Long id, boolean lock) {
        return jdbcTemplate.queryForList("SELECT opportunity_id,receivable_plan_id,status,amount FROM channel_receivable_deduction"
                + " WHERE id=? AND tenant_id=? AND deleted=0" + (lock ? " FOR UPDATE" : ""), id, tenant())
                .stream().findFirst().orElseThrow(() -> exception(INVALID_REFERENCE));
    }

    private Long opportunityId(Long planId) {
        return jdbcTemplate.queryForList("SELECT c.opportunity_id FROM channel_receivable_plan p JOIN channel_contract c"
                + " ON c.id=p.contract_id AND c.tenant_id=p.tenant_id AND c.deleted=0 AND c.kind='own'"
                + " WHERE p.id=? AND p.tenant_id=? AND p.deleted=0", Long.class, planId, tenant())
                .stream().findFirst().orElseThrow(() -> exception(INVALID_REFERENCE));
    }

    private ReceivablePlanDO lockPlan(Long planId, Long opportunityId) {
        businessGuard.lockOpportunityForFinance(opportunityId);
        ReceivablePlanDO observed = planMapper.selectById(planId);
        if (observed == null) {
            throw exception(INVALID_REFERENCE);
        }
        businessGuard.lock("channel_contract", observed.getContractId());
        ReceivablePlanDO plan = planMapper.selectForUpdate(planId);
        if (plan == null || !"active".equals(plan.getStatus())) {
            throw exception(INVALID_STATE);
        }
        return plan;
    }

    private Long tenant() {
        return ChannelTenantContext.tenantId();
    }
}
