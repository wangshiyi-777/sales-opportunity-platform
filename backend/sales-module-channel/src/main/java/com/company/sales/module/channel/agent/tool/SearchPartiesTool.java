package com.company.sales.module.channel.agent.tool;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.common.ChannelRowUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 按名称搜索参与主体（客户、渠道、介绍人、付款方）。
 */
@Component
public class SearchPartiesTool extends AbstractChannelTool {

    private final JdbcTemplate jdbcTemplate;
    private final ChannelBusinessGuard businessGuard;

    public SearchPartiesTool(JdbcTemplate jdbcTemplate, ChannelBusinessGuard businessGuard) {
        super("search_parties", "搜索主体",
                "按名称搜索参与主体（客户、渠道、介绍人、付款方等），返回编号与名称。写操作里的主体直接填名称即可，系统会自动匹配。",
                "{\"type\":\"object\",\"properties\":{\"keyword\":{\"type\":\"string\",\"description\":\"名称关键字\"}},"
                        + "\"required\":[\"keyword\"]}",
                true);
        this.jdbcTemplate = jdbcTemplate;
        this.businessGuard = businessGuard;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        String keyword = StrUtil.trimToEmpty(input.getStr("keyword"));
        if (keyword.isEmpty()) {
            return error("请提供主体名称关键字");
        }
        businessGuard.requirePermission("channel:assistant:query");
        List<Map<String, Object>> rows = ChannelRowUtils.rows(jdbcTemplate.queryForList("SELECT id, name, kind FROM channel_party"
                + " WHERE tenant_id=? AND deleted=0 AND name LIKE ? ORDER BY id DESC LIMIT 10", ChannelTenantContext.tenantId(), "%" + keyword + "%"));
        return ok("找到 " + rows.size() + " 个主体", rows);
    }
}
