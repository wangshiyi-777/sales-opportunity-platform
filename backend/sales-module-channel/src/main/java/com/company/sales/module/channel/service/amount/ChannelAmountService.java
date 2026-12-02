package com.company.sales.module.channel.service.amount;

import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelAmountSummaryVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityAmountRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static com.company.sales.module.channel.service.amount.ChannelAmountSql.*;

/**
 * 金额口径汇总：按当前用户可见范围统计，可限定单个商机。
 */
@Service
public class ChannelAmountService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    /**
     * 单个商机的金额概览：合同/应收/到账统一口径 + 商机登记金额 + 当前确认报价三层金额。
     */
    public OpportunityAmountRespVO opportunitySummary(Long opportunityId) {
        businessGuard.requireOpportunity(opportunityId, false);
        OpportunityAmountRespVO vo = BeanUtils.toBean(summarize(opportunityId), OpportunityAmountRespVO.class);
        Long tenant = ChannelTenantContext.tenantId();
        Map<String, Object> opportunity = jdbcTemplate.queryForMap("SELECT customer_budget, awarded_amount FROM channel_opportunity"
                + " WHERE id=? AND tenant_id=? AND deleted=0", opportunityId, tenant);
        vo.setCustomerBudget((BigDecimal) opportunity.get("customer_budget"));
        vo.setAwardedAmount((BigDecimal) opportunity.get("awarded_amount"));
        List<Map<String, Object>> quotes = jdbcTemplate.queryForList("SELECT version_no, our_cost_amount, channel_settlement_amount,"
                + " channel_external_amount FROM channel_quote_version WHERE opportunity_id=? AND tenant_id=? AND deleted=0"
                + " AND status='confirmed' ORDER BY version_no DESC LIMIT 1", opportunityId, tenant);
        if (!quotes.isEmpty()) {
            Map<String, Object> quote = quotes.get(0);
            vo.setConfirmedQuoteVersionNo(((Number) quote.get("version_no")).intValue());
            vo.setQuoteOurCostAmount((BigDecimal) quote.get("our_cost_amount"));
            vo.setQuoteChannelSettlementAmount((BigDecimal) quote.get("channel_settlement_amount"));
            vo.setQuoteChannelExternalAmount((BigDecimal) quote.get("channel_external_amount"));
        }
        return vo;
    }

    public ChannelAmountSummaryVO summarize(Long opportunityId) {
        return summarize(opportunityId, null);
    }

    /**
     * @param opportunityId 为空表示统计全部可见商机
     * @param ownerUserId 按商机负责人筛选，为空不过滤
     */
    public ChannelAmountSummaryVO summarize(Long opportunityId, Long ownerUserId) {
        String scope = " AND op.tenant_id=? AND op.deleted=0 AND " + businessGuard.visibility("op", false)
                + (opportunityId == null ? "" : " AND op.id=" + opportunityId.longValue())
                + (ownerUserId == null ? "" : " AND op.owner_user_id=" + ownerUserId.longValue());
        String contractJoin = " FROM channel_contract c JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id"
                + " WHERE c.tenant_id=? AND c.deleted=0";
        String planJoin = " FROM channel_receivable_plan p JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id"
                + " AND c.deleted=0 AND c.kind='own' JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id"
                + " WHERE p.tenant_id=? AND p.deleted=0 AND p.status='active'";

        ChannelAmountSummaryVO vo = new ChannelAmountSummaryVO();
        vo.setUpstreamContractAmount(decimal("SELECT COALESCE(SUM(" + EFFECTIVE_AMOUNT + "),0)" + contractJoin
                + " AND c.kind='upstream' AND " + SIGNED + scope, opportunityId));
        vo.setOwnContractAmount(decimal("SELECT COALESCE(SUM(" + EFFECTIVE_AMOUNT + "),0)" + contractJoin
                + " AND c.kind='own' AND " + SIGNED + scope, opportunityId));
        vo.setPendingOwnContractCount(count("SELECT COUNT(*)" + contractJoin
                + " AND c.kind='own' AND c.status IN ('draft','pending_sign')" + scope, opportunityId));
        vo.setPendingOwnContractAmount(decimal("SELECT COALESCE(SUM(c.amount),0)" + contractJoin
                + " AND c.kind='own' AND c.status IN ('draft','pending_sign')" + scope, opportunityId));
        vo.setReceivableAmount(decimal("SELECT COALESCE(SUM(p.amount),0)" + planJoin + scope, opportunityId));
        vo.setReceivedAmount(decimal("SELECT COALESCE(SUM(" + PLAN_ALLOCATED + "),0)" + planJoin + scope, opportunityId));
        vo.setOverdueAmount(decimal("SELECT COALESCE(SUM(p.amount - " + PLAN_SETTLED + "),0)" + planJoin
                + " AND " + SIGNED + " AND " + PLAN_OVERDUE + scope, opportunityId));
        vo.setInvoicedAmount(decimal("SELECT COALESCE(SUM(" + CONTRACT_INVOICED + "),0)" + contractJoin
                + " AND c.kind='own'" + scope, opportunityId));
        vo.setInvoicedUnreceivedAmount(decimal("SELECT COALESCE(SUM(GREATEST(" + PLAN_INVOICED + " - " + PLAN_SETTLED + ",0)),0)"
                + planJoin + scope, opportunityId));
        // 未收按合同算：签了合同但还没排应收计划的部分也是没收到的钱（与老板四个数一致）
        vo.setDeductedAmount(decimal("SELECT COALESCE(SUM(" + CONTRACT_DEDUCTED + "),0)" + contractJoin
                + " AND c.kind='own' AND " + SIGNED + scope, opportunityId));
        vo.setUnpaidAmount(vo.getOwnContractAmount().subtract(vo.getReceivedAmount()).subtract(vo.getDeductedAmount()).max(BigDecimal.ZERO));
        vo.setUninvoicedAmount(vo.getOwnContractAmount().subtract(vo.getInvoicedAmount()).max(BigDecimal.ZERO));
        vo.setUnplannedAmount(vo.getOwnContractAmount().subtract(vo.getReceivableAmount()).max(BigDecimal.ZERO));
        return vo;
    }

    private BigDecimal decimal(String sql, Long ignored) {
        Long tenant = ChannelTenantContext.tenantId();
        BigDecimal value = jdbcTemplate.queryForObject(sql, BigDecimal.class, tenant, tenant);
        return value == null ? BigDecimal.ZERO : value;
    }

    private Long count(String sql, Long ignored) {
        Long tenant = ChannelTenantContext.tenantId();
        Long value = jdbcTemplate.queryForObject(sql, Long.class, tenant, tenant);
        return value == null ? 0L : value;
    }

    /**
     * 批量查询商机的业务链路状态（列表页展示合同/开票/回款进度用），只返回当前用户可见的商机。
     */
    public java.util.List<com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityChainStatusRespVO> chainStatus(
            java.util.Collection<Long> opportunityIds) {
        if (opportunityIds == null || opportunityIds.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        String ids = opportunityIds.stream().filter(java.util.Objects::nonNull).distinct().limit(200)
                .map(id -> String.valueOf(id.longValue())).collect(java.util.stream.Collectors.joining(","));
        if (ids.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        Long tenant = ChannelTenantContext.tenantId();
        String scope = " AND op.tenant_id=? AND op.deleted=0 AND op.id IN (" + ids + ") AND " + businessGuard.visibility("op", false);
        java.util.Map<Long, com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityChainStatusRespVO> result =
                new java.util.LinkedHashMap<>();
        jdbcTemplate.queryForList("SELECT op.id opportunity_id FROM channel_opportunity op WHERE 1=1" + scope, tenant)
                .forEach(row -> {
                    var vo = new com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityChainStatusRespVO();
                    vo.setOpportunityId(((Number) row.get("opportunity_id")).longValue());
                    vo.setSignedContractCount(0);
                    vo.setPendingContractCount(0);
                    vo.setContractAmount(BigDecimal.ZERO);
                    vo.setInvoicedAmount(BigDecimal.ZERO);
                    vo.setReceivableAmount(BigDecimal.ZERO);
                    vo.setReceivedAmount(BigDecimal.ZERO);
                    vo.setOverdueAmount(BigDecimal.ZERO);
                    result.put(vo.getOpportunityId(), vo);
                });
        if (result.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        jdbcTemplate.queryForList("SELECT c.opportunity_id,"
                        + " SUM(CASE WHEN " + SIGNED + " THEN 1 ELSE 0 END) signed_count,"
                        + " SUM(CASE WHEN c.status IN ('draft','pending_sign') THEN 1 ELSE 0 END) pending_count,"
                        + " COALESCE(SUM(CASE WHEN " + SIGNED + " THEN " + EFFECTIVE_AMOUNT + " ELSE 0 END),0) contract_amount,"
                        + " COALESCE(SUM(" + CONTRACT_INVOICED + "),0) invoiced_amount"
                        + " FROM channel_contract c JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id"
                        + " WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own'" + scope + " GROUP BY c.opportunity_id", tenant, tenant)
                .forEach(row -> {
                    var vo = result.get(((Number) row.get("opportunity_id")).longValue());
                    if (vo == null) {
                        return;
                    }
                    vo.setSignedContractCount(((Number) row.get("signed_count")).intValue());
                    vo.setPendingContractCount(((Number) row.get("pending_count")).intValue());
                    vo.setContractAmount(toDecimal(row.get("contract_amount")));
                    vo.setInvoicedAmount(toDecimal(row.get("invoiced_amount")));
                });
        jdbcTemplate.queryForList("SELECT c.opportunity_id, COALESCE(SUM(p.amount),0) receivable_amount,"
                        + " COALESCE(SUM(" + PLAN_ALLOCATED + "),0) received_amount,"
                        + " COALESCE(SUM(CASE WHEN " + SIGNED + " AND " + PLAN_OVERDUE + " THEN p.amount - " + PLAN_SETTLED
                        + " ELSE 0 END),0) overdue_amount"
                        + " FROM channel_receivable_plan p JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id"
                        + " AND c.deleted=0 AND c.kind='own' JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id"
                        + " WHERE p.tenant_id=? AND p.deleted=0 AND p.status='active'" + scope + " GROUP BY c.opportunity_id", tenant, tenant)
                .forEach(row -> {
                    var vo = result.get(((Number) row.get("opportunity_id")).longValue());
                    if (vo == null) {
                        return;
                    }
                    vo.setReceivableAmount(toDecimal(row.get("receivable_amount")));
                    vo.setReceivedAmount(toDecimal(row.get("received_amount")));
                    vo.setOverdueAmount(toDecimal(row.get("overdue_amount")));
                });
        result.values().forEach(vo -> vo.setStage(chainStage(vo)));
        return new java.util.ArrayList<>(result.values());
    }

    static String chainStage(com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityChainStatusRespVO vo) {
        if (vo.getSignedContractCount() == null || vo.getSignedContractCount() == 0) {
            return vo.getPendingContractCount() != null && vo.getPendingContractCount() > 0 ? "pending_sign" : "no_contract";
        }
        BigDecimal contract = vo.getContractAmount();
        BigDecimal invoiced = vo.getInvoicedAmount();
        BigDecimal received = vo.getReceivedAmount();
        if (contract.signum() > 0 && received.compareTo(contract) >= 0) {
            return "received";
        }
        if (received.signum() > 0) {
            return "receiving";
        }
        if (invoiced.signum() == 0) {
            return "signed";
        }
        return invoiced.compareTo(contract) >= 0 ? "invoiced" : "invoicing";
    }

    private static BigDecimal toDecimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }
}
