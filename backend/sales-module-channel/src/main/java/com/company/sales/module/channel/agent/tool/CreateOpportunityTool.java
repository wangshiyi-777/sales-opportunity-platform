package com.company.sales.module.channel.agent.tool;

import com.company.sales.module.channel.service.agent.ChannelAgentOperations;
import org.springframework.stereotype.Component;

/**
 * 新增商机（写操作：用户在卡片上确认后执行）。
 */
@Component
public class CreateOpportunityTool extends ChannelWriteTool {

    public CreateOpportunityTool(ChannelAgentOperations operations) {
        super("create_opportunity", "新增商机",
                "用户描述了一个新商机时调用：创建渠道商机，并按名称关联最终客户/渠道/介绍人（不存在的确认后新建），把情况说明记为首条跟进。名称必填，其余没提到的留空，不要编造。",
                "{\"type\": \"object\", \"properties\": {\"name\": {\"type\": \"string\", \"description\": \"商机名称，简洁，如「XX医院信息化项目」\"}, \"customerName\": {\"type\": \"string\", \"description\": \"最终客户名称\"}, \"channelName\": {\"type\": \"string\", \"description\": \"渠道/合作伙伴名称\"}, \"introducerName\": {\"type\": \"string\", \"description\": \"介绍人名称\"}, \"customerBudget\": {\"type\": \"number\", \"description\": \"客户预算（元），200 万写 2000000\"}, \"costPrice\": {\"type\": \"number\", \"description\": \"成本价（我们报的开发成本，元）\"}, \"agreedPrice\": {\"type\": \"number\", \"description\": \"约定价（电信约定给我们的价格，元）\"}, \"expectedSignDate\": {\"type\": \"string\", \"description\": \"预计签约或招标日期 yyyy-MM-dd\"}, \"source\": {\"type\": \"string\", \"description\": \"来源，如 渠道推荐、老客户、展会\"}, \"summary\": {\"type\": \"string\", \"description\": \"用户描述的情况要点，记为首条跟进\"}, \"nextAction\": {\"type\": \"string\", \"description\": \"下一步动作\"}, \"nextFollowUpDate\": {\"type\": \"string\", \"description\": \"下次跟进日期 yyyy-MM-dd\"}}, \"required\": [\"name\"]}",
                ChannelAgentOperations.CREATE_OPPORTUNITY, operations);
    }
}
