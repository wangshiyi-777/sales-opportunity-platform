package com.company.sales.module.channel.agent.tool;

import com.company.sales.module.channel.service.agent.ChannelAgentOperations;
import org.springframework.stereotype.Component;

/**
 * 登记留存利润支出或补记（写操作：用户在卡片上确认后执行）。
 */
@Component
public class RegisterRetainedProfitTool extends ChannelWriteTool {

    public RegisterRetainedProfitTool(ChannelAgentOperations operations) {
        super("register_retained_profit", "登记留存利润支出/补记",
                "留存利润是电信多给我们、存在我们公司的钱。用户说「商务费 1000 从留存里出」「从利润里扣了」时调用，direction=out；"
                        + "说要补记一笔留存时 direction=in。不抵扣欠款。",
                "{\"type\": \"object\", \"properties\": {\"direction\": {\"type\": \"string\", \"enum\": [\"out\", \"in\"], \"description\": \"out 支出、in 补记\"}, \"amount\": {\"type\": \"number\", \"description\": \"金额（元）\"}, \"purpose\": {\"type\": \"string\", \"description\": \"用途，如 商务费\"}, \"opportunityId\": {\"type\": \"integer\", \"description\": \"关联项目编号，可不传\"}, \"channelName\": {\"type\": \"string\", \"description\": \"渠道，如 太仓电信；关联项目时可不传\"}, \"occurredDate\": {\"type\": \"string\", \"description\": \"yyyy-MM-dd，默认今天\"}, \"source\": {\"type\": \"string\", \"description\": \"用户原话\"}}, \"required\": [\"amount\"]}",
                ChannelAgentOperations.RETAINED_ENTRY, operations);
    }
}
