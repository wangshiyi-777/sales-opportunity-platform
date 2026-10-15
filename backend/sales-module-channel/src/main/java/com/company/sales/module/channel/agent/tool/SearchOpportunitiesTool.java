package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.service.mobile.ChannelMobileQueryService;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 按名称搜索商机。
 */
@Component
public class SearchOpportunitiesTool extends AbstractChannelTool {

    private final ChannelMobileQueryService queryService;

    public SearchOpportunitiesTool(ChannelMobileQueryService queryService) {
        super("search_opportunities", "搜索商机",
                "按名称或编码关键字搜索商机，返回编号(id)、名称、阶段、下一步。用户提到某个项目/商机名称时先用它找到 opportunityId。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"keyword\":{\"type\":\"string\",\"description\":\"名称或编码关键字，可空表示最近更新的\"},"
                        + "\"mine\":{\"type\":\"boolean\",\"description\":\"是否只看我负责的\"},"
                        + "\"limit\":{\"type\":\"integer\",\"description\":\"返回条数，默认 10\"}"
                        + "}}",
                true);
        this.queryService = queryService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        Integer limit = input.getInt("limit");
        List<Map<String, Object>> rows = queryService.opportunities(input.getStr("keyword"), input.getBool("mine"),
                limit == null ? 10 : Math.min(limit, 30));
        return ok("找到 " + rows.size() + " 个商机", rows);
    }
}
