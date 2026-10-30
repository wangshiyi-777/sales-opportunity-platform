package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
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

    public SolutionItemsTool(JdbcTemplate jdbcTemplate) {
        super("solution_items", "读方案功能清单",
                "读某个商机**已确认**方案的功能清单（模块、功能名、说明）。对照合同范围时用它作为「应该有什么」。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"opportunityId\":{\"type\":\"integer\",\"description\":\"商机编号\"}"
                        + "},\"required\":[\"opportunityId\"]}",
                true);
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        Long opportunityId = input.getLong("opportunityId");
        if (opportunityId == null) {
            return error("缺少商机编号");
        }
        List<Map<String, Object>> items = jdbcTemplate.queryForList(
                "SELECT v.version_no AS versionNo, i.module_name AS moduleName, i.name AS name,"
                        + " i.description AS description"
                        + " FROM channel_solution_item i"
                        + " JOIN channel_solution_version v ON v.id = i.solution_version_id"
                        + " WHERE v.opportunity_id = ? AND v.status = 'confirmed'"
                        + "   AND v.tenant_id = ? AND v.deleted = 0 AND i.deleted = 0"
                        + " ORDER BY v.version_no DESC, i.item_no",
                opportunityId, ChannelTenantContext.tenantId());
        return ok("共 " + items.size() + " 条已确认功能", items);
    }
}
