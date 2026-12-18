package com.company.sales.module.channel.service.receivableledger;

import com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerPlanStatsRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Map;

import static com.company.sales.module.channel.service.amount.ChannelAmountSql.*;

/**
 * F-25：回款计划的「真实逾期 vs 没定约定日」统计。
 *
 * <p>线上大量应收计划是 {@code milestone} 且 {@code due_date} 为空，
 * {@link com.company.sales.module.channel.service.amount.ChannelAmountSql#PLAN_OVERDUE} 永远不成立，
 * 于是「逾期」恒为 0、回款预测全是 0，但页面上还写着「没有超 90 天的老账」这类全称断言，会骗人。
 *
 * <p>这里不改任何业务计算口径，只如实把两件事分开算清：
 * <ul>
 *   <li>真实逾期：有效计划、有到期日、已过期、仍有未核销余额；</li>
 *   <li>没定收款日：有效计划、{@code due_date} 为空、仍有余额——这部分钱没法自动判断逾期，只能靠人补日期。</li>
 * </ul>
 */
@Service
public class ChannelReceivablePlanStatsService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    /** 只统计已签本方合同上的有效应收计划；带租户与可见性 */
    private String planFrom() {
        return " FROM channel_receivable_plan p"
                + " JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id AND c.deleted=0"
                + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                + " WHERE p.tenant_id=? AND p.deleted=0 AND p.status='active' AND c.kind='own' AND " + SIGNED
                + " AND " + businessGuard.visibility("op", false);
    }

    public ReceivableLedgerPlanStatsRespVO planStats() {
        businessGuard.requirePermission("channel:receivable-plan:query");
        String balance = "p.amount - " + PLAN_SETTLED;
        Map<String, Object> row = jdbcTemplate.queryForMap("SELECT"
                + " COALESCE(SUM(CASE WHEN p.due_date IS NOT NULL AND p.due_date < CURRENT_DATE AND " + balance + " > 0"
                + "   THEN " + balance + " ELSE 0 END),0) overdue_amount,"
                + " SUM(CASE WHEN p.due_date IS NOT NULL AND p.due_date < CURRENT_DATE AND " + balance + " > 0"
                + "   THEN 1 ELSE 0 END) overdue_count,"
                + " COALESCE(SUM(CASE WHEN p.due_date IS NULL AND " + balance + " > 0 THEN " + balance + " ELSE 0 END),0) no_due_amount,"
                + " SUM(CASE WHEN p.due_date IS NULL AND " + balance + " > 0 THEN 1 ELSE 0 END) no_due_count,"
                + " COUNT(*) plan_count"
                + planFrom(), ChannelTenantContext.tenantId());
        ReceivableLedgerPlanStatsRespVO vo = new ReceivableLedgerPlanStatsRespVO();
        vo.setOverdueAmount(decimal(row.get("overdue_amount")));
        vo.setOverdueCount(intOf(row.get("overdue_count")));
        vo.setNoDueAmount(decimal(row.get("no_due_amount")));
        vo.setNoDueCount(intOf(row.get("no_due_count")));
        vo.setPlanCount(intOf(row.get("plan_count")));
        return vo;
    }

    private static BigDecimal decimal(Object value) {
        return value == null ? BigDecimal.ZERO : new BigDecimal(value.toString());
    }

    private static int intOf(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }
}
