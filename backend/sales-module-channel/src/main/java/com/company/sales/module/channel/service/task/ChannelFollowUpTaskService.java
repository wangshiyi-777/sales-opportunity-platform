package com.company.sales.module.channel.service.task;

import com.company.sales.module.channel.controller.admin.followup.vo.FollowUpSaveReqVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.followup.FollowUpService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * E-61：跟进面板「下一步生成待办」。
 *
 * <p>商务第一次就把「下一步做什么、哪天做」写在跟进里，可到了那天往往没人提醒——
 * 这里把跟进里那句下一步直接落成一条内部待办（收件人是跟进人自己），日期取跟进里填的建议下次跟进时间。
 *
 * <p>边界：
 *  - 写待办是「动数据」，与建跟进同一条权限（{@code channel:follow-up:create}）+ 本单写可见性；
 *  - 幂等键由「商机 + 跟进编号」拼成，同一份跟进重复点只会有一条待办；
 *  - 待办类型 {@code manual_follow_up} 不在任何自动提醒规则里，不会被风险扫描重复生成。
 */
@Service
public class ChannelFollowUpTaskService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private FollowUpService followUpService;

    /**
     * 建跟进时顺带建待办。
     *
     * @param followUp 已经落库的跟进（返回值里带了编号）
     * @param request  原始请求（下一步动作与计划日期在这里）
     * @return 新建的待办编号；不需要建时返回 null
     */
    @Transactional(rollbackFor = Exception.class)
    public Long createForFollowUp(Long followUpId, FollowUpSaveReqVO request) {
        if (followUpId == null || request.getNextAction() == null || request.getNextAction().isBlank()) {
            return null;
        }
        businessGuard.requirePermission("channel:follow-up:create");
        businessGuard.lockOpportunity(request.getOpportunityId());
        Long actor = businessGuard.actor();
        Long owner = request.getAuthorUserId() == null ? actor : request.getAuthorUserId();
        String dedupKey = "follow-up-" + followUpId;
        List<Map<String, Object>> exists = jdbcTemplate.queryForList(
                "SELECT id FROM channel_task WHERE tenant_id=? AND dedup_key=? AND deleted=0",
                ChannelTenantContext.tenantId(), dedupKey);
        if (!exists.isEmpty()) {
            return ((Number) exists.getFirst().get("id")).longValue();
        }
        LocalDateTime due = request.getNextFollowUpTime() == null
                ? LocalDate.now().plusDays(1).atTime(9, 0)
                : request.getNextFollowUpTime();
        jdbcTemplate.update("INSERT INTO channel_task(opportunity_id, owner_user_id, dedup_key, kind, target_type,"
                        + " target_id, title, content, due_time, status, creator, updater, tenant_id)"
                        + " VALUES(?,?,?,'manual_follow_up','follow_up',?,?,?,?,'pending',?,?,?)",
                request.getOpportunityId(), owner, dedupKey, followUpId,
                truncate(request.getNextAction().trim(), 200),
                truncate(request.getContent() == null ? request.getNextAction() : request.getContent(), 1000),
                due, String.valueOf(actor), String.valueOf(actor), ChannelTenantContext.tenantId());
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM channel_task WHERE tenant_id=? AND dedup_key=? AND deleted=0",
                Long.class, ChannelTenantContext.tenantId(), dedupKey);
        businessGuard.record(request.getOpportunityId(), "follow_up", followUpId, "task_from_followup", null,
                Map.of("taskId", id == null ? 0L : id, "dueTime", due.toString()), "把下一步生成待办");
        return id;
    }

    private static String truncate(String text, int max) {
        return text.length() > max ? text.substring(0, max) : text;
    }

    /** 测试与排查用：列出某商机从跟进生成的待办 */
    public List<Long> taskIdsOf(Long opportunityId) {
        List<Long> ids = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT id FROM channel_task WHERE tenant_id=? AND opportunity_id=? AND deleted=0 AND kind='manual_follow_up'",
                ChannelTenantContext.tenantId(), opportunityId)) {
            ids.add(((Number) row.get("id")).longValue());
        }
        return ids;
    }
}
