package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 读某商机已确认方案的功能清单。
 *
 * <p>只取 {@code status='confirmed'} 的方案版本下的条目——已确认的才算数，草稿不给模型看。
 */
@Component
public class SolutionItemsTool extends AbstractChannelTool {

    private final JdbcTemplate jdbcTemplate;
    private final ChannelBusinessGuard businessGuard;

    public SolutionItemsTool(JdbcTemplate jdbcTemplate, ChannelBusinessGuard businessGuard) {
        super("solution_items", "读方案功能清单",
                "读某个商机**已确认**方案的功能清单（模块、功能名、说明）。对照合同范围时用它作为「应该有什么」。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"opportunityId\":{\"type\":\"integer\",\"description\":\"商机编号\"}"
                        + "},\"required\":[\"opportunityId\"]}",
                true);
        this.jdbcTemplate = jdbcTemplate;
        this.businessGuard = businessGuard;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        // R6-05：读方案功能清单与手工查看一样，必须带助手权限 + 该商机可见性校验，
        // 且 SQL 按 is 关联商机套 tenant 与 visibility 过滤，避免误入白名单后成水平越权。
        businessGuard.requirePermission("channel:assistant:query");
        Long opportunityId = input.getLong("opportunityId");
        if (opportunityId == null) {
            return error("缺少商机编号");
        }
        businessGuard.requireOpportunity(opportunityId, false);
        List<Map<String, Object>> items = jdbcTemplate.queryForList(
                "SELECT v.version_no AS versionNo, i.module_name AS moduleName, i.name AS name,"
                        + " i.description AS description"
                        + " FROM channel_solution_item i"
                        + " JOIN channel_solution_version v ON v.id = i.solution_version_id"
                        + " JOIN channel_opportunity op ON op.id = v.opportunity_id"
                        + "   AND op.tenant_id = v.tenant_id AND op.deleted = 0"
                        + " WHERE v.opportunity_id = ? AND v.status = 'confirmed'"
                        + "   AND v.tenant_id = ? AND v.deleted = 0 AND i.deleted = 0"
                        + "   AND " + businessGuard.visibility("op", false)
                        + " ORDER BY v.version_no DESC, i.item_no",
                opportunityId, ChannelTenantContext.tenantId());
        return ok("共 " + items.size() + " 条已确认功能", items);
    }
}
