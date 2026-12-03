package com.company.sales.module.channel.service.dashboard;

import com.company.sales.module.channel.controller.admin.common.vo.ChannelAmountSummaryVO;
import com.company.sales.module.channel.controller.admin.dashboard.vo.ChannelDashboardRespVO;
import com.company.sales.module.channel.controller.admin.task.vo.ChannelRiskRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.amount.ChannelAmountService;
import com.company.sales.module.channel.service.reminder.ChannelReminderService;
import com.company.sales.module.channel.service.metrics.ChannelBossMetricsService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.company.sales.module.channel.service.amount.ChannelAmountSql.*;

/**
 * 渠道经营看板：汇总商机、金额口径与风险，并提供按渠道汇总、阶段漏斗。
 *
 * <p>金额口径统一由 {@link ChannelAmountService} / {@link com.company.sales.module.channel.service.amount.ChannelAmountSql} 提供。
 * 按渠道汇总时，合同未指定结算渠道的，归入商机主渠道；都没有的归入「未指定渠道」，保证各渠道合计与总数一致。
 */
@Service
public class ChannelDashboardService {

    private static final List<String> STAGES = List.of("new", "discovery", "proposal", "quotation", "negotiation", "won", "lost");

    @Resource
    private ChannelBossMetricsService metricsService;
    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelReminderService reminderService;
    /** 四期：历史静态缺漏拆分 */
    @Resource
    private com.company.sales.module.channel.service.reminder.ChannelStaleRiskSplitter staleSplitter;
    @Resource
    private ChannelAmountService amountService;

    public ChannelDashboardRespVO summary() {
        return summary(null);
    }

    public ChannelDashboardRespVO summary(Long requestedOwnerUserId) {
        businessGuard.requirePermission("channel:dashboard:query");
        boolean secret = businessGuard.hasPermission("channel:finance:secret");
        boolean contractAccess = businessGuard.hasPermission("channel:finance:contract");
        boolean presales = businessGuard.hasPermission("channel:finance:presales");
        // 四期修复：原来把「有售前能力且没有总控权」的人一律锁成只看自己，
        // 商务主管（data_scope=4 管全组）也被锁死，看不到下属的单子。
        // 真正的可见性由 businessGuard.visibility("op", false) 按数据范围算（个人隔离 / 部门范围都已包含），
        // 这里只在调用方显式指定了负责人时才追加过滤。
        Long ownerUserId = requestedOwnerUserId;
        Long tenant = ChannelTenantContext.tenantId();
        String scope = " AND " + businessGuard.visibility("op", false)
                + (ownerUserId == null ? "" : " AND op.owner_user_id=" + ownerUserId.longValue());

        ChannelDashboardRespVO vo = new ChannelDashboardRespVO();
        // 阶段漏斗与商机数
        List<ChannelDashboardRespVO.StageStat> stages = new ArrayList<>();
        Map<String, ChannelDashboardRespVO.StageStat> byStage = new HashMap<>();
        jdbcTemplate.query("SELECT op.stage, COUNT(*) cnt, COALESCE(SUM(op.customer_budget),0) budget FROM channel_opportunity op"
                + " WHERE op.tenant_id=? AND op.deleted=0" + scope + " GROUP BY op.stage", rs -> {
            ChannelDashboardRespVO.StageStat stat = new ChannelDashboardRespVO.StageStat();
            stat.setStage(rs.getString("stage"));
            stat.setCount(rs.getLong("cnt"));
            stat.setBudgetAmount(nz(rs.getBigDecimal("budget")));
            byStage.put(stat.getStage(), stat);
        }, tenant);
        for (String stage : STAGES) {
            ChannelDashboardRespVO.StageStat stat = byStage.get(stage);
            if (stat == null) {
                stat = new ChannelDashboardRespVO.StageStat();
                stat.setStage(stage);
                stat.setCount(0L);
                stat.setBudgetAmount(BigDecimal.ZERO);
            }
            stages.add(stat);
        }
        vo.setStages(stages);
        vo.setOpportunityCount(stages.stream().mapToLong(ChannelDashboardRespVO.StageStat::getCount).sum());
        vo.setActiveOpportunityCount(stages.stream().filter(stat -> !List.of("won", "lost").contains(stat.getStage()))
                .mapToLong(ChannelDashboardRespVO.StageStat::getCount).sum());

        // 金额口径
        ChannelAmountSummaryVO amounts = amountService.summarize(null, ownerUserId);
        vo.setUpstreamContractAmount(amounts.getUpstreamContractAmount());
        vo.setOwnContractAmount(amounts.getOwnContractAmount());
        vo.setPendingOwnContractCount(amounts.getPendingOwnContractCount());
        vo.setPendingOwnContractAmount(amounts.getPendingOwnContractAmount());
        vo.setReceivableAmount(amounts.getReceivableAmount());
        vo.setReceivedAmount(amounts.getReceivedAmount());
        vo.setUnpaidAmount(amounts.getUnpaidAmount());
        vo.setOverdueAmount(amounts.getOverdueAmount());
        vo.setUnplannedAmount(amounts.getUnplannedAmount());
        vo.setInvoicedAmount(amounts.getInvoicedAmount());
        vo.setUninvoicedAmount(amounts.getUninvoicedAmount());
        vo.setInvoicedUnreceivedAmount(amounts.getInvoicedUnreceivedAmount());
        // 研发小卡片：交付中的定开项目数、本周提交数、未处理的 blocker 数
        // 与看板其他数字同口径：套商机可见范围，并按「负责人」筛选
        String ownerFilter = ownerUserId == null ? "" : " AND p.owner_user_id=" + ownerUserId;
        String blockerOwnerFilter = ownerUserId == null ? "" : " AND p2.owner_user_id=" + ownerUserId;
        String devOwnerFilter = ownerUserId == null ? "" : " AND project.owner_user_id=" + ownerUserId;
        Map<String, Object> dev = jdbcTemplate.queryForMap("SELECT"
                + " (SELECT COUNT(*) FROM channel_project p"
                + "   LEFT JOIN channel_opportunity o ON o.id=p.opportunity_id AND o.tenant_id=p.tenant_id AND o.deleted=0"
                + "   WHERE p.tenant_id=? AND p.deleted=0 AND p.need_dev=b'1' AND p.status='delivering'"
                + "   AND (p.opportunity_id IS NULL OR " + businessGuard.visibility("o", false) + ")" + ownerFilter + ") delivering,"
                + " (SELECT COUNT(*) FROM channel_dev_commit commit"
                + "   JOIN channel_dev_repository repo ON repo.id=commit.repository_id AND repo.tenant_id=commit.tenant_id"
                + "   JOIN channel_project p ON p.id=repo.project_id AND p.tenant_id=repo.tenant_id AND p.deleted=0"
                + "   LEFT JOIN channel_opportunity o2 ON o2.id=p.opportunity_id AND o2.tenant_id=p.tenant_id AND o2.deleted=0"
                + "   WHERE commit.tenant_id=? AND commit.deleted=0 AND repo.deleted=0"
                + "   AND commit.committed_at>=DATE_SUB(CURDATE(), INTERVAL WEEKDAY(CURDATE()) DAY)"
                + "   AND (p.opportunity_id IS NULL OR " + businessGuard.visibility("o2", false) + ")" + ownerFilter + ") week_commits,"
                + " (SELECT COUNT(*) FROM channel_ai_review_issue issue"
                + "   JOIN channel_dev_repository repo2 ON repo2.id=issue.repository_id AND repo2.tenant_id=issue.tenant_id"
                + "   JOIN channel_project p2 ON p2.id=repo2.project_id AND p2.tenant_id=repo2.tenant_id AND p2.deleted=0"
                + "   LEFT JOIN channel_opportunity o3 ON o3.id=p2.opportunity_id AND o3.tenant_id=p2.tenant_id AND o3.deleted=0"
                + "   WHERE issue.tenant_id=? AND issue.deleted=0 AND repo2.deleted=0 AND issue.severity='blocker'"
                + "   AND issue.status IN ('open','adopted')"
                + "   AND (p2.opportunity_id IS NULL OR " + businessGuard.visibility("o3", false) + ")" + blockerOwnerFilter + ") open_blockers",
                ChannelTenantContext.tenantId(), ChannelTenantContext.tenantId(), ChannelTenantContext.tenantId());
        vo.setDeliveringProjectCount(((Number) dev.get("delivering")).longValue());
        vo.setWeekCommitCount(((Number) dev.get("week_commits")).longValue());
        vo.setOpenBlockerCount(((Number) dev.get("open_blockers")).longValue());
        // 交付中金额：同样套可见范围与负责人筛选，与回款台账口径一致
        vo.setDeliveringAmount(jdbcTemplate.queryForObject("SELECT COALESCE(SUM(plan.amount),0)"
                + " FROM channel_receivable_plan plan"
                + " JOIN channel_project project ON project.own_contract_id=plan.contract_id"
                + "   AND project.tenant_id=plan.tenant_id AND project.deleted=0"
                + " LEFT JOIN channel_opportunity o4 ON o4.id=project.opportunity_id AND o4.tenant_id=plan.tenant_id"
                + "   AND o4.deleted=0"
                + " WHERE plan.tenant_id=? AND plan.deleted=0 AND plan.status='active' AND plan.trigger_type='milestone'"
                + " AND project.status NOT IN ('accepted','closed')"
                + " AND (project.opportunity_id IS NULL OR " + businessGuard.visibility("o4", false) + ")" + devOwnerFilter,
                BigDecimal.class, ChannelTenantContext.tenantId()));
        // 老板四个数中的两个计数：取统一指标（全公司口径），按负责人筛选时不显示，避免与周报对不上
        if (ownerUserId == null) {
            ChannelBossMetricsService.BossMetrics boss = metricsService.current();
            vo.setWonNotSignedCount(boss.getWonNotSignedCount());
            vo.setWonNotSignedAmount(boss.getWonNotSignedAmount());
            vo.setSignedNotReceivedCount(boss.getSignedNotReceivedCount());
        }

        // 风险明细 + 计数
        List<ChannelRiskRespVO> allRisks = reminderService.risksForDashboard();
        if (ownerUserId != null) {
            allRisks = allRisks.stream().filter(risk -> Objects.equals(ownerUserId, risk.getOwnerUserId())).toList();
        }
        // 四期：把「超过 60 天的静态缺漏」拆出去，别把近期真待办挤没
        var riskSplit = staleSplitter.split(allRisks);
        List<ChannelRiskRespVO> risks = riskSplit.recent();
        // 四期：历史老账条按方案 §3.2 只给总控 / 商务看；
        // 纯财务（只有合同权、没有售前权）不显示这条——那是商务侧的补价/补签工作。
        boolean showStale = secret || presales;
        vo.setStaleRiskCount(showStale ? (long) riskSplit.stale().size() : 0L);
        Map<Long, String> names = opportunityNames(risks, tenant);
        Map<String, Long> riskCounts = new LinkedHashMap<>();
        List<ChannelDashboardRespVO.Risk> riskList = new ArrayList<>();
        for (ChannelRiskRespVO risk : risks) {
            riskCounts.merge(risk.getKind(), 1L, Long::sum);
            ChannelDashboardRespVO.Risk item = new ChannelDashboardRespVO.Risk();
            item.setKind(risk.getKind());
            item.setOpportunityId(risk.getOpportunityId());
            item.setChannelPartyId(risk.getChannelPartyId());
            item.setOpportunityName(names.get(risk.getOpportunityId()));
            item.setOwnerUserId(risk.getOwnerUserId());
            item.setTitle(risk.getTitle());
            item.setDueTime(risk.getDueTime());
            item.setTargetType(risk.getTargetType());
            item.setTargetId(risk.getTargetId());
            item.setContractId(risk.getContractId());
            item.setAmount(risk.getAmount());
            riskList.add(item);
        }
        vo.setRiskCounts(riskCounts);
        vo.setRisks(riskList);

        vo.setChannels(secret ? channelStats(tenant, scope) : List.of());
        if (!secret) {
            vo.setUpstreamContractAmount(null);
        }
        if (!presales) {
            stages.forEach(stage -> stage.setBudgetAmount(null));
        }
        if (!contractAccess) {
            vo.setOwnContractAmount(null);
            vo.setPendingOwnContractCount(null);
            vo.setPendingOwnContractAmount(null);
            vo.setWonNotSignedCount(null);
            vo.setWonNotSignedAmount(null);
            vo.setSignedNotReceivedCount(null);
            vo.setUnpaidAmount(null);
            vo.setUnplannedAmount(null);
            vo.setInvoicedAmount(null);
            vo.setUninvoicedAmount(null);
            vo.setInvoicedUnreceivedAmount(null);
            vo.setReceivableAmount(null);
            vo.setReceivedAmount(null);
            vo.setOverdueAmount(null);
            vo.setDeliveringAmount(null);
        }
        return vo;
    }

    private List<ChannelDashboardRespVO.ChannelStat> channelStats(Long tenant, String scope) {
        String channelKey = "COALESCE(c.settlement_channel_party_id, op.primary_channel_party_id)";
        String contractFrom = " FROM channel_contract c JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                + " WHERE c.tenant_id=? AND c.deleted=0 AND " + SIGNED + scope;
        String planFrom = " FROM channel_receivable_plan p JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id AND c.deleted=0 AND c.kind='own'"
                + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                + " WHERE p.tenant_id=? AND p.deleted=0 AND p.status='active'" + scope;
        Map<Long, ChannelDashboardRespVO.ChannelStat> channels = new LinkedHashMap<>();
        jdbcTemplate.query("SELECT " + channelKey + " AS cid,"
                + " COALESCE(SUM(CASE WHEN c.kind='upstream' THEN " + EFFECTIVE_AMOUNT + " END),0) AS upstream_amt,"
                + " COALESCE(SUM(CASE WHEN c.kind='own' THEN " + EFFECTIVE_AMOUNT + " END),0) AS own_amt"
                + contractFrom + " GROUP BY " + channelKey, rs -> {
            ChannelDashboardRespVO.ChannelStat stat = channels.computeIfAbsent(key(rs.getObject("cid")), this::newStat);
            stat.setUpstreamContractAmount(nz(rs.getBigDecimal("upstream_amt")));
            stat.setOwnContractAmount(nz(rs.getBigDecimal("own_amt")));
        }, tenant);
        jdbcTemplate.query("SELECT " + channelKey + " AS cid, COALESCE(SUM(p.amount),0) AS amt, COALESCE(SUM(" + PLAN_ALLOCATED + "),0) AS received"
                + planFrom + " GROUP BY " + channelKey, rs -> {
            ChannelDashboardRespVO.ChannelStat stat = channels.computeIfAbsent(key(rs.getObject("cid")), this::newStat);
            stat.setReceivableAmount(nz(rs.getBigDecimal("amt")));
            stat.setReceivedAmount(nz(rs.getBigDecimal("received")));
        }, tenant);
        List<Long> ids = channels.keySet().stream().filter(id -> id > 0).toList();
        Map<Long, String> names = partyNames(ids, tenant);
        channels.values().forEach(stat -> {
            stat.setUnpaidAmount(stat.getOwnContractAmount().subtract(stat.getReceivedAmount()).max(BigDecimal.ZERO));
            if (stat.getChannelPartyId() == null) {
                stat.setChannelName("未指定渠道（直客）");
            } else {
                stat.setChannelName(names.getOrDefault(stat.getChannelPartyId(), String.valueOf(stat.getChannelPartyId())));
            }
        });
        List<ChannelDashboardRespVO.ChannelStat> result = new ArrayList<>(channels.values());
        result.sort((a, b) -> b.getOwnContractAmount().add(b.getUpstreamContractAmount())
                .compareTo(a.getOwnContractAmount().add(a.getUpstreamContractAmount())));
        return result;
    }

    /** 未指定渠道用 0 作为分组键 */
    private Long key(Object value) {
        return value == null ? 0L : ((Number) value).longValue();
    }

    private ChannelDashboardRespVO.ChannelStat newStat(Long channelId) {
        ChannelDashboardRespVO.ChannelStat stat = new ChannelDashboardRespVO.ChannelStat();
        stat.setChannelPartyId(channelId == 0L ? null : channelId);
        stat.setUpstreamContractAmount(BigDecimal.ZERO);
        stat.setOwnContractAmount(BigDecimal.ZERO);
        stat.setReceivableAmount(BigDecimal.ZERO);
        stat.setReceivedAmount(BigDecimal.ZERO);
        stat.setUnpaidAmount(BigDecimal.ZERO);
        return stat;
    }

    private Map<Long, String> partyNames(List<Long> ids, Long tenant) {
        Map<Long, String> names = new HashMap<>();
        if (ids.isEmpty()) {
            return names;
        }
        String placeholders = ids.stream().map(id -> "?").collect(Collectors.joining(","));
        List<Object> args = new ArrayList<>(ids);
        args.add(tenant);
        jdbcTemplate.query("SELECT id,name FROM channel_party WHERE id IN (" + placeholders + ") AND tenant_id=? AND deleted=0",
                rs -> {
                    names.put(rs.getLong("id"), rs.getString("name"));
                }, args.toArray());
        return names;
    }

    private Map<Long, String> opportunityNames(List<ChannelRiskRespVO> risks, Long tenant) {
        List<Long> ids = risks.stream().map(ChannelRiskRespVO::getOpportunityId).filter(java.util.Objects::nonNull).distinct()
                .collect(Collectors.toList());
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

    private BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
