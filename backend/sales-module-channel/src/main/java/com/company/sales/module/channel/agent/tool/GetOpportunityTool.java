package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.service.mobile.ChannelMobileQueryService;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 商机详情。
 */
@Component
public class GetOpportunityTool extends AbstractChannelTool {

    private final ChannelMobileQueryService queryService;

    public GetOpportunityTool(ChannelMobileQueryService queryService) {
        super("get_opportunity", "商机详情",
                "获取一个商机的详情：阶段、金额口径（合同/开票/回款）、最近跟进、待办、联系人。",
                "{\"type\":\"object\",\"properties\":{\"opportunityId\":{\"type\":\"integer\",\"description\":\"商机编号\"}},"
                        + "\"required\":[\"opportunityId\"]}",
                true);
        this.queryService = queryService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        Long id = input.getLong("opportunityId");
        if (id == null) {
            return error("缺少商机编号，请先用 search_opportunities 查找");
        }
        Map<String, Object> detail = queryService.opportunity(id);
        return ok("已获取商机详情", detail);
    }
}
