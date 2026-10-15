package com.company.sales.module.channel.agent.tool;

import com.company.sales.module.channel.service.agent.ChannelAgentOperations;
import org.springframework.stereotype.Component;

/**
 * 登记电信还款（写操作：用户在卡片上确认后执行）。
 */
@Component
public class RegisterDebtRepaymentTool extends ChannelWriteTool {

    public RegisterDebtRepaymentTool(ChannelAgentOperations operations) {
        super("register_debt_repayment", "登记电信还款",
                "用户说电信还了（补了）一笔差额款时调用：登记电信还款，冲减电信欠款总额。",
                "{\"type\": \"object\", \"properties\": {\"channelName\": {\"type\": \"string\", \"description\": \"还款的渠道，如 太仓电信、季总\"}, \"amount\": {\"type\": \"number\", \"description\": \"还款金额（元）\"}, \"repaidDate\": {\"type\": \"string\", \"description\": \"还款日期 yyyy-MM-dd，默认今天\"}, \"remark\": {\"type\": \"string\", \"description\": \"说明\"}}, \"required\": [\"amount\"]}",
                ChannelAgentOperations.DEBT_REPAYMENT, operations);
    }
}
