package com.company.sales.module.channel.agent.tool;

import com.company.sales.module.channel.service.agent.ChannelAgentOperations;
import org.springframework.stereotype.Component;

/**
 * 修改成本价/约定价（写操作：用户在卡片上确认后执行）。
 */
@Component
public class UpdateOpportunityPricesTool extends ChannelWriteTool {

    public UpdateOpportunityPricesTool(ChannelAgentOperations operations) {
        super("update_opportunity_prices", "修改成本价/约定价",
                "用户说某个项目的成本价、约定价（电信约定给我们的价）是多少时调用：修改商机上的成本价/约定价，用于计算电信欠款。没提到的价格不要传。",
                "{\"type\": \"object\", \"properties\": {\"opportunityId\": {\"type\": \"integer\", \"description\": \"商机编号\"}, \"costPrice\": {\"type\": \"number\", \"description\": \"成本价（元）\"}, \"agreedPrice\": {\"type\": \"number\", \"description\": \"约定价（元）\"}}, \"required\": [\"opportunityId\"]}",
                ChannelAgentOperations.UPDATE_PRICES, operations);
    }
}
