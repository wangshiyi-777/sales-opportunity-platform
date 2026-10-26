package com.company.sales.module.channel.agent.tool;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import com.company.sales.framework.security.core.util.SecurityFrameworkUtils;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 某项目研发进展：项目状态、是否定开、已挂仓库、最近提交、未处理的严重问题。
 *
 * <p>只读工具，回答「XX 项目开发到哪了、还有什么严重问题」。
 */
@Component
public class ProjectDevProgressTool extends AbstractChannelTool {

    private final JdbcTemplate jdbcTemplate;
    private final ChannelBusinessGuard businessGuard;

    public ProjectDevProgressTool(JdbcTemplate jdbcTemplate, ChannelBusinessGuard businessGuard) {
        super("project_dev_progress", "项目研发进展",
                "查询某个项目的研发进展：项目状态、是否定开、挂的代码仓库、最近提交、未处理的 blocker 问题。"
                        + "用户问「XX 项目开发到哪了」「还有什么严重问题」「开发停了吗」时调用。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"projectName\":{\"type\":\"string\",\"description\":\"项目名或商机名，支持模糊匹配\"}}}",
                true);
        this.jdbcTemplate = jdbcTemplate;
        this.businessGuard = businessGuard;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        // 与手工查看一致：要有研发查看权限，并按商机可见范围过滤
        businessGuard.requirePermission("channel:project-dev:query");
        String keyword = input.getStr("projectName");
        if (StrUtil.isBlank(keyword)) {
            return ok("请告诉我项目名", Map.of("items", List.of()));
        }
        Long tenant = ChannelTenantContext.tenantId();
        String like = "%" + keyword.trim() + "%";
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        List<Map<String, Object>> projects = jdbcTemplate.queryForList("SELECT p.id, p.name, p.status, p.need_dev,"
                + " p.dev_status_text, p.source FROM channel_project p"
                + " LEFT JOIN channel_opportunity o ON o.id=p.opportunity_id AND o.tenant_id=p.tenant_id AND o.deleted=0"
                + " WHERE p.tenant_id=? AND p.deleted=0 AND (p.name LIKE ? OR o.name LIKE ?)"
                + " AND ((p.opportunity_id IS NOT NULL AND " + businessGuard.visibility("o", false) + ")"
                + "   OR (p.opportunity_id IS NULL AND p.owner_user_id=" + userId + "))"
                + " ORDER BY p.id DESC LIMIT 5", tenant, like, like);
        if (projects.isEmpty()) {
            return ok("没找到匹配「" + keyword + "」的项目", Map.of("items", List.of()));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("count", projects.size());
        data.put("items", projects.stream().map(project -> {
            Long projectId = ((Number) project.get("id")).longValue();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("project", project.get("name"));
            item.put("status", project.get("status"));
            item.put("needDev", project.get("need_dev"));
            item.put("devStatusText", project.get("dev_status_text"));
            item.put("source", project.get("source"));
            List<Map<String, Object>> repos = jdbcTemplate.queryForList("SELECT r.name, r.web_url, r.last_activity_at,"
                    + " r.last_commit_synced_at FROM channel_dev_repository r WHERE r.tenant_id=? AND r.deleted=0"
                    + " AND r.project_id=? ORDER BY r.last_activity_at DESC", tenant, projectId);
            item.put("repos", repos);
            item.put("lastCommitAt", jdbcTemplate.query("SELECT MAX(commit.committed_at) FROM channel_dev_commit commit"
                            + " JOIN channel_dev_repository r ON r.id=commit.repository_id AND r.tenant_id=commit.tenant_id"
                            + " WHERE commit.tenant_id=? AND commit.deleted=0 AND r.project_id=?",
                    (row, index) -> row.getTimestamp(1), tenant, projectId).stream().findFirst().orElse(null));
            item.put("openBlockers", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_ai_review_issue issue"
                            + " JOIN channel_dev_repository r ON r.id=issue.repository_id AND r.tenant_id=issue.tenant_id"
                            + " WHERE issue.tenant_id=? AND issue.deleted=0 AND r.project_id=?"
                            + " AND issue.severity='blocker' AND issue.status IN ('open','adopted')",
                    Long.class, tenant, projectId));
            return item;
        }).toList());
        return ok("匹配到 " + projects.size() + " 个项目", data);
    }

}
