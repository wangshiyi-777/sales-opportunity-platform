package com.company.sales.module.channel.service.dashboard;

import com.company.sales.module.channel.controller.admin.dashboard.vo.ChannelDashboardRespVO;
import com.company.sales.module.channel.controller.admin.task.vo.ChannelRiskRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.reminder.ChannelReminderService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 渠道经营看板：汇总商机、金额口径与风险，并提供按渠道汇总。
 */
@Service
public class ChannelDashboardService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelReminderService reminderService;

    public ChannelDashboardRespVO summary() {
        businessGuard.requirePermission("channel:dashboard:query");
        Long tenant = ChannelTenantContext.tenantId();
        String vis = businessGuard.visibility("op", false);

        ChannelDashboardRespVO vo = new ChannelDashboardRespVO();
        vo.setOpportunityCount(queryLong(
                "SELECT COUNT(*) FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND " + vis, tenant));
        vo.setActiveOpportunityCount(queryLong(
                "SELECT COUNT(*) FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0"
                        + " AND op.stage IN ('new','discovery','proposal','quotation','negotiation') AND " + vis, tenant));

        vo.setOwnContractAmount(queryDecimal(
                "SELECT COALESCE(SUM(c.amount),0) FROM channel_contract c"
                        + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                        + " WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND c.status IN ('signed','terminated') AND " + vis,
                tenant));
        vo.setReceivableAmount(queryDecimal(
                "SELECT COALESCE(SUM(p.amount),0) FROM channel_receivable_plan p"
                        + " JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id AND c.deleted=0 AND c.kind='own'"
                        + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                        + " WHERE p.tenant_id=? AND p.deleted=0 AND p.status='active' AND " + vis,
                tenant));
        vo.setReceivedAmount(queryDecimal(
                "SELECT COALESCE(SUM(a.amount),0) FROM channel_receipt_allocation a"
                        + " JOIN channel_receivable_plan p ON p.id=a.receivable_plan_id AND p.tenant_id=a.tenant_id AND p.deleted=0"
                        + " JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id AND c.deleted=0 AND c.kind='own'"
                        + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                        + " WHERE a.tenant_id=? AND a.deleted=0 AND a.status='active' AND " + vis,
                tenant));
        vo.setOverdueAmount(queryDecimal(
                "SELECT COALESCE(SUM(p.amount - COALESCE((SELECT SUM(a.amount) FROM channel_receipt_allocation a"
                        + " WHERE a.receivable_plan_id=p.id AND a.tenant_id=p.tenant_id AND a.deleted=0 AND a.status='active'),0)),0)"
                        + " FROM channel_receivable_plan p"
                        + " JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id AND c.deleted=0 AND c.kind='own'"
                        + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                        + " WHERE p.tenant_id=? AND p.deleted=0 AND p.status='active' AND p.due_date IS NOT NULL AND p.due_date < CURRENT_DATE"
                        + " AND p.amount > COALESCE((SELECT SUM(a2.amount) FROM channel_receipt_allocation a2"
                        + " WHERE a2.receivable_plan_id=p.id AND a2.tenant_id=p.tenant_id AND a2.deleted=0 AND a2.status='active'),0)"
                        + " AND " + vis,
                tenant));

        // 风险明细 + 计数
        List<ChannelRiskRespVO> risks = reminderService.risksForDashboard();
        Map<Long, String> names = opportunityNames(risks, tenant);
        Map<String, Long> riskCounts = new LinkedHashMap<>();
        List<ChannelDashboardRespVO.Risk> riskList = new ArrayList<>();
        for (ChannelRiskRespVO risk : risks) {
            riskCounts.merge(risk.getKind(), 1L, Long::sum);
            ChannelDashboardRespVO.Risk item = new ChannelDashboardRespVO.Risk();
            item.setKind(risk.getKind());
            item.setOpportunityId(risk.getOpportunityId());
            item.setOpportunityName(names.get(risk.getOpportunityId()));
            item.setOwnerUserId(risk.getOwnerUserId());
            item.setTitle(risk.getTitle());
            item.setDueTime(risk.getDueTime());
            riskList.add(item);
        }
        vo.setRiskCounts(riskCounts);
        vo.setRisks(riskList);

        // 按渠道汇总
        Map<Long, ChannelDashboardRespVO.ChannelStat> channels = new LinkedHashMap<>();
        jdbcTemplate.query(
                "SELECT c.settlement_channel_party_id AS cid, MAX(p.name) AS cname, COALESCE(SUM(c.amount),0) AS amt"
                        + " FROM channel_contract c"
                        + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                        + " LEFT JOIN channel_party p ON p.id=c.settlement_channel_party_id AND p.tenant_id=c.tenant_id AND p.deleted=0"
                        + " WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND c.status IN ('signed','terminated')"
                        + " AND c.settlement_channel_party_id IS NOT NULL AND " + vis
                        + " GROUP BY c.settlement_channel_party_id",
                rs -> {
                    ChannelDashboardRespVO.ChannelStat stat = channels.computeIfAbsent(rs.getLong("cid"), this::newStat);
                    stat.setChannelName(rs.getString("cname"));
                    stat.setOwnContractAmount(nz(rs.getBigDecimal("amt")));
                }, tenant);
        jdbcTemplate.query(
                "SELECT c.settlement_channel_party_id AS cid, COALESCE(SUM(p.amount),0) AS amt"
                        + " FROM channel_receivable_plan p"
                        + " JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id AND c.deleted=0 AND c.kind='own'"
                        + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                        + " WHERE p.tenant_id=? AND p.deleted=0 AND p.status='active' AND c.settlement_channel_party_id IS NOT NULL AND " + vis
                        + " GROUP BY c.settlement_channel_party_id",
                rs -> {
                    ChannelDashboardRespVO.ChannelStat stat = channels.computeIfAbsent(rs.getLong("cid"), this::newStat);
                    stat.setReceivableAmount(nz(rs.getBigDecimal("amt")));
                }, tenant);
        jdbcTemplate.query(
                "SELECT c.settlement_channel_party_id AS cid, COALESCE(SUM(a.amount),0) AS amt"
                        + " FROM channel_receipt_allocation a"
                        + " JOIN channel_receivable_plan p ON p.id=a.receivable_plan_id AND p.tenant_id=a.tenant_id AND p.deleted=0"
                        + " JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id AND c.deleted=0 AND c.kind='own'"
                        + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                        + " WHERE a.tenant_id=? AND a.deleted=0 AND a.status='active' AND c.settlement_channel_party_id IS NOT NULL AND " + vis
                        + " GROUP BY c.settlement_channel_party_id",
                rs -> {
                    ChannelDashboardRespVO.ChannelStat stat = channels.computeIfAbsent(rs.getLong("cid"), this::newStat);
                    stat.setReceivedAmount(nz(rs.getBigDecimal("amt")));
                }, tenant);
        vo.setChannels(new ArrayList<>(channels.values()));
        return vo;
    }

    private ChannelDashboardRespVO.ChannelStat newStat(Long channelId) {
        ChannelDashboardRespVO.ChannelStat stat = new ChannelDashboardRespVO.ChannelStat();
        stat.setChannelPartyId(channelId);
        stat.setOwnContractAmount(BigDecimal.ZERO);
        stat.setReceivableAmount(BigDecimal.ZERO);
        stat.setReceivedAmount(BigDecimal.ZERO);
        return stat;
    }

    private Map<Long, String> opportunityNames(List<ChannelRiskRespVO> risks, Long tenant) {
        List<Long> ids = risks.stream().map(ChannelRiskRespVO::getOpportunityId).distinct().collect(Collectors.toList());
        Map<Long, String> names = new HashMap<>();
        if (ids.isEmpty()) {
            return names;
        }
        String placeholders = ids.stream().map(id -> "?").collect(Collectors.joining(","));
        List<Object> args = new ArrayList<>(ids);
        args.add(tenant);
        jdbcTemplate.query("SELECT id,name FROM channel_opportunity WHERE id IN (" + placeholders + ") AND tenant_id=? AND deleted=0",
                rs -> {
                    names.put(rs.getLong("id"), rs.getString("name"));
                }, args.toArray());
        return names;
    }

    private Long queryLong(String sql, Object... args) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0L : value;
    }

    private BigDecimal queryDecimal(String sql, Object... args) {
        return nz(jdbcTemplate.queryForObject(sql, BigDecimal.class, args));
    }

    private BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
