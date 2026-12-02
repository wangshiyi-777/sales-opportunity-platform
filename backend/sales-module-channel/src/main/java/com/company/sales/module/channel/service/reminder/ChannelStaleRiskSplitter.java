package com.company.sales.module.channel.service.reminder;

import com.company.sales.module.channel.controller.admin.task.vo.ChannelRiskRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 四期：把「历史静态缺漏」从近期真待办里拆出来（方案 §3.1 第 3 条）。
 *
 * <p>真实历史数据里，大量导入的老项目会持续产生「缺成本价 / 缺约定价 / 本方合同未签 / 待排应收」
 * 这类静态挂账提醒，把当前真正要处理的事情挤到看不见。这里按「时间 + 类型白名单」把它们拆出去。
 *
 * <p><b>铁律</b>：
 * <ul>
 *   <li>时间判据用「最后活动时间」{@code COALESCE(last_follow_up_time, update_time, create_time)}，
 *       不用创建时间——建档早但最近还在推进的项目必须留在明面；</li>
 *   <li>只折叠静态缺漏类；平账待审批、超范围待拍板、财务指令、7 天内跟进、
 *       临期/超期里程碑、近期到期应收一律不折叠。</li>
 * </ul>
 */
@Component
public class ChannelStaleRiskSplitter {

    /** 超过这个天数且属于静态缺漏类，就收进「历史老账待补齐」 */
    public static final int STALE_DAYS = 60;

    /** 允许折叠的静态缺漏类提醒（白名单，宁可少折叠也别漏掉真待办） */
    private static final Set<String> STATIC_KINDS = new HashSet<>(Set.of(
            "stale_opportunity",          // 商机停滞
            "own_contract_unsigned",      // 本方合同未签
            "unplanned_receivable",       // 已签但未排应收
            "milestone_template_missing"  // 无里程碑（历史导入常见）
    ));

    @Resource
    private JdbcTemplate jdbcTemplate;

    /** 是否为「超过 60 天的静态缺漏」 */
    public boolean isStale(ChannelRiskRespVO risk, Map<Long, java.time.LocalDateTime> lastActivity) {
        if (risk == null || risk.getKind() == null) {
            return false;
        }
        // 缺价格类没有独立 kind，它们由商机列表的 missing 标记体现，这里只处理有 kind 的提醒
        if (!STATIC_KINDS.contains(risk.getKind())) {
            return false;
        }
        if (risk.getOpportunityId() == null) {
            return false;
        }
        java.time.LocalDateTime activity = lastActivity.get(risk.getOpportunityId());
        if (activity == null) {
            return false;
        }
        return activity.isBefore(java.time.LocalDateTime.now().minusDays(STALE_DAYS));
    }

    /**
     * 一次查出这批商机的「最后活动时间」（跟进 > 更新 > 创建）。
     */
    public Map<Long, java.time.LocalDateTime> lastActivityOf(List<ChannelRiskRespVO> risks) {
        Map<Long, java.time.LocalDateTime> result = new java.util.LinkedHashMap<>();
        List<Long> ids = new ArrayList<>();
        for (ChannelRiskRespVO risk : risks) {
            if (risk.getOpportunityId() != null && !ids.contains(risk.getOpportunityId())) {
                ids.add(risk.getOpportunityId());
            }
        }
        if (ids.isEmpty()) {
            return result;
        }
        String in = ids.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT id, COALESCE(last_follow_up_time, update_time, create_time) AS last_activity"
                        + " FROM channel_opportunity WHERE tenant_id=? AND id IN (" + in + ")",
                ChannelTenantContext.tenantId())) {
            Object value = row.get("last_activity");
            if (value instanceof java.sql.Timestamp ts) {
                result.put(((Number) row.get("id")).longValue(), ts.toLocalDateTime());
            } else if (value instanceof java.time.LocalDateTime dt) {
                result.put(((Number) row.get("id")).longValue(), dt);
            }
        }
        return result;
    }

    /** 拆成两组：近期真待办 + 历史老账 */
    public Split split(List<ChannelRiskRespVO> risks) {
        Map<Long, java.time.LocalDateTime> lastActivity = lastActivityOf(risks);
        List<ChannelRiskRespVO> recent = new ArrayList<>();
        List<ChannelRiskRespVO> stale = new ArrayList<>();
        for (ChannelRiskRespVO risk : risks) {
            (isStale(risk, lastActivity) ? stale : recent).add(risk);
        }
        return new Split(recent, stale);
    }

    /** 拆分结果 */
    public record Split(List<ChannelRiskRespVO> recent, List<ChannelRiskRespVO> stale) {
    }
}
