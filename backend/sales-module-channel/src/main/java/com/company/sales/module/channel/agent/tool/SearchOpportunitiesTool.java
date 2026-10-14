package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityPageReqVO;
import com.company.sales.module.channel.dal.dataobject.opportunity.OpportunityDO;
import com.company.sales.module.channel.service.opportunity.OpportunityService;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 搜索商机：按名称/阶段/编码查询商机列表。
 */
@Component
public class SearchOpportunitiesTool extends AbstractChannelTool {

    private final OpportunityService opportunityService;

    public SearchOpportunitiesTool(OpportunityService opportunityService) {
        super("search_opportunities", "搜索商机",
                "按名称关键字或阶段查询商机列表，返回商机编号、名称、阶段等。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"keyword\":{\"type\":\"string\",\"description\":\"商机名称关键字\"},"
                        + "\"stage\":{\"type\":\"string\",\"description\":\"阶段：new/discovery/proposal/quotation/negotiation/won/lost\"},"
                        + "\"limit\":{\"type\":\"integer\",\"description\":\"返回条数上限，默认 10\"}"
                        + "}}",
                true);
        this.opportunityService = opportunityService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        OpportunityPageReqVO req = new OpportunityPageReqVO();
        req.setName(input.getStr("keyword"));
        req.setStage(input.getStr("stage"));
        Integer limit = input.getInt("limit");
        req.setPageNo(1);
        req.setPageSize(limit == null ? 10 : limit);
        PageResult<OpportunityDO> page = opportunityService.getOpportunityPage(req);
        List<Map<String, Object>> rows = page.getList().stream().map(o -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("商机编号", o.getId());
            row.put("编码", o.getCode());
            row.put("名称", o.getName());
            row.put("阶段", o.getStage());
            row.put("负责人", o.getOwnerUserId());
            return row;
        }).toList();
        return ok("共 " + page.getTotal() + " 个商机，返回 " + rows.size() + " 条", rows);
    }
}