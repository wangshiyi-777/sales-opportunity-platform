package com.company.sales.module.channel.agent.tool;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.dal.dataobject.opportunity.OpportunityDO;
import com.company.sales.module.channel.service.opportunity.OpportunityService;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 变更商机阶段（写操作，需人工确认后执行）。
 */
@Component
public class ChangeOpportunityStageTool extends AbstractChannelTool {

    private final OpportunityService opportunityService;

    public ChangeOpportunityStageTool(OpportunityService opportunityService) {
        super("change_opportunity_stage", "变更商机阶段",
                "把商机推进到目标阶段。跳过阶段时需填写原因。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"opportunityId\":{\"type\":\"integer\",\"description\":\"商机编号\"},"
                        + "\"targetStage\":{\"type\":\"string\",\"description\":\"目标阶段\",\"enum\":[\"new\",\"discovery\",\"proposal\",\"quotation\",\"negotiation\",\"won\",\"lost\"]},"
                        + "\"reason\":{\"type\":\"string\",\"description\":\"变更原因（回退或跳阶段时必填）\"}"
                        + "},\"required\":[\"opportunityId\",\"targetStage\"]}",
                false);
        this.opportunityService = opportunityService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        Long opportunityId = input.getLong("opportunityId");
        String targetStage = input.getStr("targetStage");
        if (opportunityId == null || StrUtil.isBlank(targetStage)) {
            return error("商机编号与目标阶段不能为空");
        }
        OpportunityDO current = opportunityService.getOpportunity(opportunityId);
        if (current == null) {
            return error("商机不存在");
        }
        ChannelStatusReqVO req = new ChannelStatusReqVO();
        req.setId(opportunityId);
        req.setLockVersion(current.getLockVersion());
        req.setStatus(targetStage);
        req.setReason(input.getStr("reason"));
        opportunityService.changeStage(req);
        return ok("商机阶段已变更为「" + targetStage + "」",
                Map.of("opportunityId", opportunityId, "from", current.getStage(), "to", targetStage));
    }
}