package com.company.sales.module.channel.service.agent;

import org.junit.jupiter.api.Test;

import static com.company.sales.module.channel.service.pipeline.ChannelPipelineQueryService.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 未配置大模型时的规则识别：常见的链路提问要能落到正确的查询口径。
 */
class ChannelAgentRulesTest {

    @Test
    void pipelineQuestionsMapToFixedQueries() {
        assertEquals(UNSIGNED_CONTRACT, ChannelAgentService.rulePipelineType("有哪些项目还没有签合同"));
        assertEquals(SIGNED_NOT_INVOICED, ChannelAgentService.rulePipelineType("那些签合同了没有开票"));
        assertEquals(INVOICED_NOT_RECEIVED, ChannelAgentService.rulePipelineType("哪些开票了没有收款"));
        assertEquals(INVOICED_NOT_RECEIVED, ChannelAgentService.rulePipelineType("开了票还没回款的项目"));
        assertEquals(OVERDUE_RECEIVABLE, ChannelAgentService.rulePipelineType("我的逾期回款"));
        assertEquals(STALE_OPPORTUNITY, ChannelAgentService.rulePipelineType("哪些商机好久没跟进了"));
        assertEquals(PENDING_SIGN, ChannelAgentService.rulePipelineType("待签的合同有哪些"));
        assertNull(ChannelAgentService.rulePipelineType("帮我新增一个商机"));
    }
}
