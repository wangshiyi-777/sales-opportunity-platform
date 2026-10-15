package com.company.sales.module.channel.agent.tool;

import com.company.sales.module.channel.service.agent.ChannelAgentOperations;
import org.springframework.stereotype.Component;

/**
 * 记录跟进（写操作：用户在卡片上确认后执行）。
 */
@Component
public class AddFollowUpTool extends ChannelWriteTool {

    public AddFollowUpTool(ChannelAgentOperations operations) {
        super("add_follow_up", "记录跟进",
                "用户描述了与客户/渠道的一次沟通时调用：记录一条跟进。需要 opportunityId，不知道时先用 search_opportunities 查。",
                "{\"type\": \"object\", \"properties\": {\"opportunityId\": {\"type\": \"integer\", \"description\": \"商机编号\"}, \"content\": {\"type\": \"string\", \"description\": \"沟通内容\"}, \"method\": {\"type\": \"string\", \"description\": \"方式\", \"enum\": [\"phone\", \"chat\", \"meeting\", \"email\", \"other\"]}, \"nextAction\": {\"type\": \"string\", \"description\": \"下一步动作\"}, \"nextFollowUpDate\": {\"type\": \"string\", \"description\": \"下次跟进日期 yyyy-MM-dd\"}}, \"required\": [\"opportunityId\", \"content\"]}",
                ChannelAgentOperations.RECORD_FOLLOW_UP, operations);
    }
}
