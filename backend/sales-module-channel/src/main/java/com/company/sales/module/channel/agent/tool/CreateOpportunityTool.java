package com.company.sales.module.channel.agent.tool;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySaveReqVO;
import com.company.sales.module.channel.service.opportunity.OpportunityService;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 新增商机（写操作，需人工确认后执行）。
 */
@Component
public class CreateOpportunityTool extends AbstractChannelTool {

    private final OpportunityService opportunityService;

    public CreateOpportunityTool(OpportunityService opportunityService) {
        super("create_opportunity", "新增商机",
                "创建一个新的渠道商机。至少需要商机名称；编码可省略（自动生成）。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"name\":{\"type\":\"string\",\"description\":\"商机名称\"},"
                        + "\"code\":{\"type\":\"string\",\"description\":\"商机编码，可省略\"},"
                        + "\"customerBudget\":{\"type\":\"number\",\"description\":\"客户预算（元）\"},"
                        + "\"remark\":{\"type\":\"string\",\"description\":\"备注\"}"
                        + "},\"required\":[\"name\"]}",
                false);
        this.opportunityService = opportunityService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        String name = input.getStr("name");
        if (StrUtil.isBlank(name)) {
            return error("商机名称不能为空");
        }
        OpportunitySaveReqVO req = new OpportunitySaveReqVO();
        req.setName(name);
        req.setCode(StrUtil.blankToDefault(input.getStr("code"), "OPP" + System.currentTimeMillis()));
        req.setOwnerUserId(currentUserId());
        req.setCurrency("CNY");
        if (input.get("customerBudget") != null) {
            req.setCustomerBudget(input.getBigDecimal("customerBudget"));
        }
        req.setRemark(input.getStr("remark"));
        Long id = opportunityService.createOpportunity(req);
        return ok("已创建商机【" + name + "】", Map.of("opportunityId", id, "name", name));
    }
}