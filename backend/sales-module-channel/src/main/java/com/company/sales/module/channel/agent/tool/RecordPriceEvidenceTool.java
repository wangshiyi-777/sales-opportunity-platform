package com.company.sales.module.channel.agent.tool;

import com.company.sales.module.channel.service.agent.ChannelAgentOperations;
import org.springframework.stereotype.Component;

/**
 * 登记价格凭证（写操作：用户在卡片上确认后执行）。用户粘贴聊天记录时，从中提取项目、价格、日期、对方。
 */
@Component
public class RecordPriceEvidenceTool extends ChannelWriteTool {

    public RecordPriceEvidenceTool(ChannelAgentOperations operations) {
        super("record_price_evidence", "登记价格凭证",
                "用户粘贴和电信谈价的聊天记录/邮件，或说「某项目约定价是电信 X 月 X 日在微信里答应的」时调用：登记约定价（或成本价、合同价）凭证。"
                        + "从原文提取价格、谈定日期（yyyy-MM-dd）、对方经办人，content 放原文。需要 opportunityId，不确定先搜索。",
                "{\"type\": \"object\", \"properties\": {\"opportunityId\": {\"type\": \"integer\", \"description\": \"商机编号\"}, \"priceType\": {\"type\": \"string\", \"enum\": [\"agreed\", \"cost\", \"contract\"], \"description\": \"默认 agreed 约定价\"}, \"amount\": {\"type\": \"number\", \"description\": \"价格（元）\"}, \"evidenceType\": {\"type\": \"string\", \"enum\": [\"chat\", \"email\", \"document\", \"minutes\", \"verbal\"], \"description\": \"默认 chat\"}, \"occurredDate\": {\"type\": \"string\", \"description\": \"谈定日期 yyyy-MM-dd\"}, \"counterpart\": {\"type\": \"string\", \"description\": \"对方经办人\"}, \"content\": {\"type\": \"string\", \"description\": \"聊天或邮件原文\"}}, \"required\": [\"opportunityId\", \"amount\"]}",
                ChannelAgentOperations.PRICE_EVIDENCE, operations);
    }
}
