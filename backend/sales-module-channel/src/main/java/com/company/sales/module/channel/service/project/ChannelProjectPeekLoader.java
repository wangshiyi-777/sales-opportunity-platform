package com.company.sales.module.channel.service.project;

import com.company.sales.module.channel.controller.admin.project.vo.ProjectPeekRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.permission.ChannelAccessContext;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.company.sales.module.channel.service.project.ChannelProjectBoardService.dateTime;
import static com.company.sales.module.channel.service.project.ChannelProjectBoardService.number;

/**
 * 看板右侧速览（{@link ChannelProjectBoardService#peek(Long)}）的取数部分：里程碑进度、最近跟进、未完成待办。
 *
 * <p>从 {@link ChannelProjectBoardService} 抽出来只为让主类瘦身；金额与关系口径仍全部复用主类那一行
 * （{@code loadRows} + 脱敏），这里不碰价格，只补「项目跟到哪了」的三块事实。
 */
final class ChannelProjectPeekLoader {

    private final JdbcTemplate jdbcTemplate;
    private final ChannelAccessContext accessContext;

    ChannelProjectPeekLoader(JdbcTemplate jdbcTemplate, ChannelAccessContext accessContext) {
        this.jdbcTemplate = jdbcTemplate;
        this.accessContext = accessContext;
    }

    /** 里程碑进度：只看最近一个交付项目的验收节点 */
    void loadMilestones(ProjectPeekRespVO resp) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT a.status FROM channel_acceptance a WHERE a.tenant_id=? AND a.deleted=0 AND a.project_id=("
                        + "SELECT pr.id FROM channel_project pr WHERE pr.opportunity_id=? AND pr.tenant_id=? AND pr.deleted=0"
                        + " ORDER BY pr.id DESC LIMIT 1)",
                ChannelTenantContext.tenantId(), resp.getOpportunityId(), ChannelTenantContext.tenantId());
        resp.setMilestoneTotal(rows.size());
        resp.setMilestoneDone((int) rows.stream()
                .filter(item -> "passed".equals(item.get("status")) || "failed".equals(item.get("status")))
                .count());
    }

    /** 最近 3 条跟进：正文里若带渠道名，抽屉会再做一轮脱敏，这里先取原样 */
    List<ProjectPeekRespVO.FollowUp> loadFollowUps(Long opportunityId, Map<Long, String> owners) {
        List<ProjectPeekRespVO.FollowUp> items = new ArrayList<>();
        for (Map<String, Object> data : jdbcTemplate.queryForList(
                "SELECT id, author_user_id, occurred_time, method, content, next_action, next_follow_up_time"
                        + " FROM channel_follow_up WHERE opportunity_id=? AND tenant_id=? AND deleted=0"
                        + " ORDER BY occurred_time DESC, id DESC LIMIT 3",
                opportunityId, ChannelTenantContext.tenantId())) {
            ProjectPeekRespVO.FollowUp item = new ProjectPeekRespVO.FollowUp();
            item.setId(number(data.get("id")));
            item.setAuthorName(owners.get(number(data.get("author_user_id"))));
            item.setOccurredTime(dateTime(data.get("occurred_time")));
            item.setMethod((String) data.get("method"));
            // 跟进正文里常写着「跟电信王经理对过价」：非商务关系要连槽位里的渠道名一起抹掉
            String content = (String) data.get("content");
            if (!commercialRelation(opportunityId)) {
                content = maskChannelName(content, channelNameOf(opportunityId));
            }
            item.setContent(content);
            item.setNextAction((String) data.get("next_action"));
            item.setNextFollowUpTime(dateTime(data.get("next_follow_up_time")));
            items.add(item);
        }
        return items;
    }

    private boolean commercialRelation(Long opportunityId) {
        Long userId = com.company.sales.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
        return accessContext.relation(opportunityId, userId) == ChannelAccessContext.Relation.COMMERCIAL;
    }

    /** 渠道名原文只在本包内使用（抹跟进正文），不随速览下发 */
    private String channelNameOf(Long opportunityId) {
        List<String> names = jdbcTemplate.queryForList(
                "SELECT p.name FROM channel_opportunity op JOIN channel_party p ON p.id=op.primary_channel_party_id"
                        + " AND p.tenant_id=op.tenant_id AND p.deleted=0 WHERE op.id=? AND op.tenant_id=? AND op.deleted=0",
                String.class, opportunityId, ChannelTenantContext.tenantId());
        return names.isEmpty() ? null : names.get(0);
    }

    /** 把正文里的渠道方名称换成「渠道方」，其余原样保留（与手机端同一口径） */
    static String maskChannelName(String text, String channelName) {
        if (text == null || channelName == null || channelName.isBlank() || text.isEmpty()) {
            return text;
        }
        return text.replace(channelName, "渠道方");
    }

    /** 未完成待办：我管得到的交付事项 + 派给我的风险待办，按截止日排，最多 6 条 */
    List<ProjectPeekRespVO.Task> loadTasks(Long opportunityId, Map<Long, String> owners) {
        Long tenant = ChannelTenantContext.tenantId();
        List<ProjectPeekRespVO.Task> items = new ArrayList<>();
        for (Map<String, Object> data : jdbcTemplate.queryForList(
                "SELECT id, title, status, due_date, assignee_user_id FROM channel_delivery_item"
                        + " WHERE opportunity_id=? AND tenant_id=? AND deleted=0 AND status <> 'closed'"
                        + " ORDER BY (due_date IS NULL), due_date, id LIMIT 4",
                opportunityId, tenant)) {
            ProjectPeekRespVO.Task task = new ProjectPeekRespVO.Task();
            task.setId(number(data.get("id")));
            task.setTitle((String) data.get("title"));
            task.setKind("delivery_item");
            task.setStatus((String) data.get("status"));
            task.setOwnerName(owners.get(number(data.get("assignee_user_id"))));
            TaskDates.apply(task, data.get("due_date"));
            items.add(task);
        }
        for (Map<String, Object> data : jdbcTemplate.queryForList(
                "SELECT id, title, status, due_time FROM channel_task WHERE opportunity_id=? AND tenant_id=?"
                        + " AND deleted=0 AND status IN ('pending','processing')"
                        + " ORDER BY (due_time IS NULL), due_time, id LIMIT 3",
                opportunityId, tenant)) {
            ProjectPeekRespVO.Task task = new ProjectPeekRespVO.Task();
            task.setId(number(data.get("id")));
            task.setTitle((String) data.get("title"));
            task.setKind("risk");
            task.setStatus((String) data.get("status"));
            TaskDates.apply(task, data.get("due_time"));
            items.add(task);
        }
        items.sort(java.util.Comparator.comparing(ProjectPeekRespVO.Task::getDueDate,
                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())));
        return items.size() > 6 ? new ArrayList<>(items.subList(0, 6)) : items;
    }

    /** 把 date / datetime 统一成 LocalDateTime，并算出逾期天数（前端直接显示，不再各算各的） */
    private static final class TaskDates {
        private TaskDates() {
        }

        static void apply(ProjectPeekRespVO.Task task, Object value) {
            java.time.LocalDateTime due = null;
            if (value instanceof java.time.LocalDate date) {
                due = date.atStartOfDay();
            } else if (value instanceof java.sql.Date date) {
                due = date.toLocalDate().atStartOfDay();
            } else {
                due = dateTime(value);
            }
            task.setDueDate(due);
            if (due != null && due.toLocalDate().isBefore(java.time.LocalDate.now())) {
                task.setOverdueDays((int) java.time.temporal.ChronoUnit.DAYS.between(
                        due.toLocalDate(), java.time.LocalDate.now()));
            }
        }
    }
}
