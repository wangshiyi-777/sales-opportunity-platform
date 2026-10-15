package com.company.sales.module.channel.agent.tool;

import com.company.sales.module.channel.service.agent.ChannelAgentOperations;
import org.springframework.stereotype.Component;

/**
 * 登记到账（写操作：用户在卡片上确认后执行）。
 */
@Component
public class RegisterReceiptTool extends ChannelWriteTool {

    public RegisterReceiptTool(ChannelAgentOperations operations) {
        super("register_receipt", "登记到账",
                "用户说收到某商机的一笔款时调用：登记为待核验到账（不会自动核验，财务核验后再核销）。付款方按名称匹配，不存在的确认后新建。",
                "{\"type\": \"object\", \"properties\": {\"opportunityId\": {\"type\": \"integer\", \"description\": \"商机编号\"}, \"amount\": {\"type\": \"number\", \"description\": \"到账金额（元）\"}, \"payerName\": {\"type\": \"string\", \"description\": \"付款方名称\"}, \"receivedDate\": {\"type\": \"string\", \"description\": \"到账日期 yyyy-MM-dd，默认今天\"}, \"bankReference\": {\"type\": \"string\", \"description\": \"银行流水号\"}}, \"required\": [\"opportunityId\", \"amount\", \"payerName\"]}",
                ChannelAgentOperations.REGISTER_RECEIPT, operations);
    }
}
