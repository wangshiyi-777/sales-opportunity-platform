package com.company.sales.module.channel.agent.tool;

import com.company.sales.module.channel.service.agent.ChannelAgentOperations;
import org.springframework.stereotype.Component;

/**
 * 生成渠道对账单（写操作：用户在卡片上确认后执行）。
 */
@Component
public class CreateDebtStatementTool extends ChannelWriteTool {

    public CreateDebtStatementTool(ChannelAgentOperations operations) {
        super("create_debt_statement", "生成对账单",
                "用户要「给太仓电信出一份对账单」「对一下账」时调用：按渠道、截至日期生成并冻结对账单（项目三价、两项差额、留存利润、还款、还欠）。",
                "{\"type\": \"object\", \"properties\": {\"channelName\": {\"type\": \"string\", \"description\": \"对账渠道，如 太仓电信；不传表示全部渠道\"}, \"asOfDate\": {\"type\": \"string\", \"description\": \"截至日期 yyyy-MM-dd，默认今天\"}, \"ourName\": {\"type\": \"string\", \"description\": \"我方名称（抬头）\"}}}",
                ChannelAgentOperations.DEBT_STATEMENT, operations);
    }
}
