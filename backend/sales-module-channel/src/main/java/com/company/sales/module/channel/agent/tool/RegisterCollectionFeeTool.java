package com.company.sales.module.channel.agent.tool;

import com.company.sales.module.channel.service.agent.ChannelAgentOperations;
import org.springframework.stereotype.Component;

/**
 * 登记回款通道费（季总经手回款收取的费用；写操作：用户在卡片上确认后执行）。
 */
@Component
public class RegisterCollectionFeeTool extends ChannelWriteTool {

    public RegisterCollectionFeeTool(ChannelAgentOperations operations) {
        super("register_collection_fee", "登记回款通道费",
                "用户说季总（回款通道）扣了多少钱、或某个项目经季总签合同要扣几个点时调用：登记通道费。"
                        + "通道费单独留存，不算任何人欠我们的。签合同时就按点数扣的用 contract，回款时直接少给的用 receipt。",
                "{\"type\": \"object\", \"properties\": {\"opportunityId\": {\"type\": \"integer\", \"description\": \"商机编号\"}, \"collectionName\": {\"type\": \"string\", \"description\": \"回款通道，如 季总；不传取项目上设置的\"}, \"deductMode\": {\"type\": \"string\", \"enum\": [\"contract\", \"receipt\"], \"description\": \"contract 签约时扣，receipt 回款时扣\"}, \"rate\": {\"type\": \"number\", \"description\": \"费率（个点），如 6 表示 6%\"}, \"amount\": {\"type\": \"number\", \"description\": \"通道费金额（元），按费率时可不传\"}, \"occurredDate\": {\"type\": \"string\", \"description\": \"日期 yyyy-MM-dd，默认今天\"}, \"source\": {\"type\": \"string\", \"description\": \"用户原话\"}, \"remark\": {\"type\": \"string\"}}, \"required\": [\"opportunityId\"]}",
                ChannelAgentOperations.COLLECTION_FEE, operations);
    }
}
