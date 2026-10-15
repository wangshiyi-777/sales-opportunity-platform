package com.company.sales.module.channel.agent.tool;

import com.company.sales.module.channel.service.agent.ChannelAgentOperations;
import org.springframework.stereotype.Component;

/**
 * 登记待开票（写操作：用户在卡片上确认后执行）。
 */
@Component
public class RegisterInvoiceTool extends ChannelWriteTool {

    public RegisterInvoiceTool(ChannelAgentOperations operations) {
        super("register_invoice", "登记待开票",
                "用户说要开票或已开票时调用：按应收计划登记待开票，可部分开票。需要应收计划编号，先用 list_receivable_plans 找到对应期次。",
                "{\"type\": \"object\", \"properties\": {\"receivablePlanId\": {\"type\": \"integer\", \"description\": \"应收计划编号（list_receivable_plans 返回的 planId）\"}, \"amount\": {\"type\": \"number\", \"description\": \"开票金额（元）\"}, \"invoiceType\": {\"type\": \"string\", \"description\": \"normal 普票 / special 专票\", \"enum\": [\"normal\", \"special\"]}, \"remark\": {\"type\": \"string\", \"description\": \"备注，如抬头、开票内容\"}}, \"required\": [\"receivablePlanId\", \"amount\"]}",
                ChannelAgentOperations.REGISTER_INVOICE, operations);
    }
}
