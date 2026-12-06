package com.company.sales.module.channel.service.pnl;

import com.company.sales.module.channel.dal.dataobject.project.ProjectDO;
import com.company.sales.module.channel.dal.mysql.project.ProjectMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.*;

@Service
public class ChannelProjectPnlService {

    private static final BigDecimal DEFAULT_FACTOR = new BigDecimal("1.2");
    private static final BigDecimal DEFAULT_UNIT_COST = new BigDecimal("1200");

    public record Labor(BigDecimal usedManDays, BigDecimal internalCost) {}

    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private ProjectMapper projectMapper;

    public Map<String, Object> summary(Long projectId) {
        businessGuard.requirePermission("channel:project:query");
        ProjectDO project = projectMapper.selectById(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        if (project.getOpportunityId() != null) {
            businessGuard.requireOpportunity(project.getOpportunityId(), false);
        } else {
            // 四期（P-9）：内部项目（没有关联商机）原来直接放行，谁有 project:query 就能看别人的损益。
            // 与成员产出同一口径：项目负责人本人，或有研发查看权限。
            Integer visible = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM channel_project pr WHERE pr.id=? AND pr.tenant_id=? AND pr.deleted=0 AND "
                            + businessGuard.internalProjectVisibility("pr"),
                    Integer.class, projectId, com.company.sales.module.channel.framework.tenant.ChannelTenantContext.tenantId());
            if (visible == null || visible == 0) {
                throw exception(PROJECT_NOT_EXISTS);
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        boolean closed = "closed".equals(project.getStatus());
        out.put("closed", closed);
        boolean secret = businessGuard.hasPermission("channel:finance:secret");
        boolean costAccounting = businessGuard.hasPermission("channel:finance:cost-accounting");
        Labor labor = labor(project);
        if (secret || businessGuard.hasPermission("channel:change:assess")) {
            out.put("budgetManDays", project.getBudgetManDays());
            out.put("usedManDays", labor.usedManDays());
        }
        if (!costAccounting && !secret) {
            return out;
        }

        Long opportunityId = project.getOpportunityId();
        Long tenant = ChannelTenantContext.tenantId();
        var ledger = jdbcTemplate.queryForMap("SELECT COALESCE(SUM(" + EFFECTIVE_AMOUNT + "),0) effective,"
                        + " COALESCE(SUM(" + CONTRACT_RECEIVED + "),0) received,COALESCE(SUM(" + CONTRACT_INVOICED + "),0) invoiced,"
                        + " COALESCE(SUM((" + EFFECTIVE_AMOUNT + " - COALESCE((SELECT SUM(d.amount) FROM channel_receivable_deduction d"
                        + " WHERE d.contract_id=c.id AND d.tenant_id=c.tenant_id AND d.deleted=0 AND d.status='approved'"
                        + " AND d.deduction_type='settlement_cut'),0))/(1+c.default_tax_rate/100)),0) net_income,"
                        + " COALESCE(SUM((SELECT SUM(d.amount) FROM channel_receivable_deduction d"
                        + " WHERE d.contract_id=c.id AND d.tenant_id=c.tenant_id AND d.deleted=0 AND d.status='approved'"
                        + " AND d.deduction_type='bank_fee')),0) bank_fee"
                        + " FROM channel_contract c WHERE c.opportunity_id=? AND c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND " + SIGNED
                        + " AND (? IS NULL OR c.id=?)",
                opportunityId, tenant, project.getOwnContractId(), project.getOwnContractId());
        // 四期（B-18）：其他类应付（软件授权、差旅代付等）同样是项目花的钱，一并算进外部成本；
        // 只有外包和采购按进项税率换算不含税成本，其他类通常拿不到进项票，原样计入。
        var payables = jdbcTemplate.queryForMap("SELECT COALESCE(SUM(CASE WHEN cost_category IN ('outsource','purchase')"
                        + " THEN amount/(1+COALESCE(input_tax_rate,0)/100) WHEN cost_category='other' THEN amount"
                        + " ELSE 0 END),0) estimated,"
                        + " COALESCE(SUM(CASE WHEN status='paid' THEN amount ELSE 0 END),0) paid FROM channel_payable"
                        + " WHERE opportunity_id=? AND tenant_id=? AND deleted=0 AND (contract_id IS NULL OR ? IS NULL OR contract_id=?)",
                opportunityId, tenant, project.getOwnContractId(), project.getOwnContractId());
        BigDecimal reimbursement = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_project_cost"
                + " WHERE opportunity_id=? AND tenant_id=? AND deleted=0 AND cost_type IN ('travel','other')", BigDecimal.class, opportunityId, tenant);
        BigDecimal income = money(ledger, "net_income");
        BigDecimal fee = money(ledger, "bank_fee");
        BigDecimal external = money(payables, "estimated").add(reimbursement).add(fee);
        BigDecimal gross = income.subtract(external);
        BigDecimal received = money(ledger, "received");
        out.put("netIncome", income);
        out.put("externalCost", external);
        out.put("bankFee", fee);
        out.put("grossProfit", gross);
        out.put("netCashFlow", received.subtract(money(payables, "paid")).subtract(reimbursement));
        out.put("taxAdvanceBase", money(ledger, "invoiced").subtract(received).max(BigDecimal.ZERO));
        if (secret) {
            BigDecimal collectionFees = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_collection_fee"
                    + " WHERE opportunity_id=? AND tenant_id=? AND deleted=0", BigDecimal.class, opportunityId, tenant);
            BigDecimal agreed = jdbcTemplate.queryForList("SELECT " + AGREED_PRICE + " FROM channel_opportunity op"
                    + " WHERE op.id=? AND op.tenant_id=? AND op.deleted=0", BigDecimal.class, opportunityId, tenant)
                    .stream().filter(java.util.Objects::nonNull).findFirst().orElse(BigDecimal.ZERO);
            BigDecimal unsignedGap = agreed.subtract(money(ledger, "effective")).max(BigDecimal.ZERO);
            out.put("internalLaborCost", labor.internalCost());
            out.put("channelUnsignedGap", unsignedGap);
            out.put("collectionFees", collectionFees);
            out.put("operatingProfit", gross.add(unsignedGap).subtract(collectionFees).subtract(labor.internalCost()));
        }
        return out;
    }

    public Labor labor(ProjectDO project) {
        if (project.getFrozenUsedManDays() != null && project.getFrozenInternalLaborCost() != null) {
            return new Labor(project.getFrozenUsedManDays(), project.getFrozenInternalLaborCost());
        }
        BigDecimal used = project.getManualManDaysOverride();
        if (used == null) {
            Long uniqueDays = jdbcTemplate.queryForObject("SELECT COUNT(DISTINCT CONCAT(COALESCE(CAST(c.user_id AS CHAR),"
                            + " LOWER(NULLIF(c.author_email,''))), '|', DATE(c.committed_at))) FROM channel_dev_commit c"
                            + " JOIN channel_dev_repository r ON r.id=c.repository_id AND r.tenant_id=c.tenant_id"
                            + " WHERE r.project_id=? AND r.tenant_id=? AND r.deleted=0 AND c.deleted=0",
                    Long.class, project.getId(), ChannelTenantContext.tenantId());
            used = BigDecimal.valueOf(uniqueDays == null ? 0 : uniqueDays)
                    .multiply(project.getManDayFactorSnapshot() == null ? DEFAULT_FACTOR : project.getManDayFactorSnapshot());
        }
        BigDecimal unit = project.getManDayCostSnapshot() == null ? DEFAULT_UNIT_COST : project.getManDayCostSnapshot();
        return new Labor(used.setScale(2, RoundingMode.HALF_UP), used.multiply(unit).setScale(2, RoundingMode.HALF_UP));
    }

    /**
     * 总控人工校准 Codeup 折算人天（manual_man_days_override）。
     *
     * <p>按 §2.5：结项冻结后（closed 且已写入冻结快照）不允许再改；负数不允许。
     * 传 null 表示清空校准值、恢复按 Codeup 活跃天 × 折算系数计算。
     * 单价仍走立项快照（man_day_cost_snapshot），历史项目不受全局单价调整影响。
     */
    @Transactional(rollbackFor = Exception.class)
    public void calibrateManDays(Long projectId, BigDecimal manualManDays) {
        businessGuard.requirePermission("channel:finance:secret");
        businessGuard.lockProjectForDelivery(projectId);
        ProjectDO project = projectMapper.selectById(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        if ("closed".equals(project.getStatus()) && project.getFrozenUsedManDays() != null) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    INVALID_STATE.getCode(), "项目已结项并冻结人力成本，不允许再校准");
        }
        if (manualManDays != null && manualManDays.signum() < 0) {
            throw exception(INVALID_AMOUNT);
        }
        BigDecimal normalized = manualManDays == null ? null : manualManDays.setScale(2, RoundingMode.HALF_UP);
        jdbcTemplate.update("UPDATE channel_project SET manual_man_days_override=?, lock_version=lock_version+1,"
                        + " updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                normalized, String.valueOf(businessGuard.actor()), projectId, ChannelTenantContext.tenantId());
        if (project.getOpportunityId() != null) {
            businessGuard.record(project.getOpportunityId(), "project", projectId, "calibrate_man_days",
                    Map.of("usedManDays", String.valueOf(project.getManualManDaysOverride() == null
                            ? "auto" : project.getManualManDaysOverride())),
                    Map.of("usedManDays", String.valueOf(normalized == null ? "auto" : normalized)),
                    normalized == null ? "清空人工校准，恢复按 Codeup 折算" : "人工校准折算人天");
        }
    }

    private static BigDecimal money(Map<String, Object> row, String field) {
        return ((BigDecimal) row.get(field)).setScale(2, RoundingMode.HALF_UP);
    }
}
