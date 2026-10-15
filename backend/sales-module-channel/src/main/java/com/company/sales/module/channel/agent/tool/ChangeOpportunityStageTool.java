package com.company.sales.module.channel.agent.tool;

import com.company.sales.module.channel.service.agent.ChannelAgentOperations;
import org.springframework.stereotype.Component;

/**
 * 变更商机阶段（写操作：用户在卡片上确认后执行）。
 */
@Component
public class ChangeOpportunityStageTool extends ChannelWriteTool {

    public ChangeOpportunityStageTool(ChannelAgentOperations operations) {
        super("change_opportunity_stage", "变更商机阶段",
                "用户说商机进入某阶段、赢单、丢单或重新打开时调用。回退、跳阶段、赢单、丢单、重开需要原因。",
                "{\"type\": \"object\", \"properties\": {\"opportunityId\": {\"type\": \"integer\", \"description\": \"商机编号\"}, \"stage\": {\"type\": \"string\", \"description\": \"目标阶段\", \"enum\": [\"new\", \"discovery\", \"proposal\", \"quotation\", \"negotiation\", \"won\", \"lost\"]}, \"reason\": {\"type\": \"string\", \"description\": \"原因或说明\"}}, \"required\": [\"opportunityId\", \"stage\"]}",
                ChannelAgentOperations.CHANGE_STAGE, operations);
    }
}
