package com.company.sales.module.channel.agent.tool;

import com.company.sales.module.channel.service.agent.ChannelAgentOperations;
import org.springframework.stereotype.Component;

/**
 * 登记需求/问题（写操作：用户在卡片上确认后执行）。
 */
@Component
public class CreateRequirementTool extends ChannelWriteTool {

    public CreateRequirementTool(ChannelAgentOperations operations) {
        super("create_requirement", "登记需求/问题",
                "用户提到客户需求或待客户确认的问题时调用：登记到商机的需求清单，状态为待客户确认。",
                "{\"type\": \"object\", \"properties\": {\"opportunityId\": {\"type\": \"integer\", \"description\": \"商机编号\"}, \"title\": {\"type\": \"string\", \"description\": \"标题\"}, \"content\": {\"type\": \"string\", \"description\": \"详细内容\"}, \"kind\": {\"type\": \"string\", \"description\": \"requirement 需求 / question 待确认问题\", \"enum\": [\"requirement\", \"question\"]}}, \"required\": [\"opportunityId\", \"title\"]}",
                ChannelAgentOperations.CREATE_REQUIREMENT, operations);
    }
}
