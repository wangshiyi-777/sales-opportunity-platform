package com.company.sales.module.channel.service.mobile;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 移动端意图规则：查询类语句不能被误判成写操作。
 */
class ChannelMobileRulesTest {

    @Test
    void askingAboutVersionStatusIsNotAWriteIntent() {
        assertEquals(ChannelMobileService.INTENT_UNKNOWN, ChannelMobileService.ruleIntent("确认一下报价版本现在啥状态"));
        assertEquals(ChannelMobileService.INTENT_UNKNOWN, ChannelMobileService.ruleIntent("方案版本确认了吗"));
    }

    @Test
    void explicitVersionCommandsAreRecognised() {
        assertEquals(ChannelMobileService.INTENT_ADJUST_VERSION, ChannelMobileService.ruleIntent("把“某某ERP”的报价版本发送给客户"));
        assertEquals(ChannelMobileService.INTENT_ADJUST_VERSION, ChannelMobileService.ruleIntent("把方案版本改成已确认"));
    }

    @Test
    void createOpportunityNameExtraction() {
        assertEquals(ChannelMobileService.INTENT_CREATE_OPPORTUNITY, ChannelMobileService.ruleIntent("帮我新增一个“某某ERP项目”商机"));
        assertEquals("某某ERP项目", ChannelMobileService.extractName("帮我新增一个“某某ERP项目”商机"));
        assertEquals("智慧园区", ChannelMobileService.extractName("新建商机，名称是智慧园区"));
        assertEquals("ABC平台", ChannelMobileService.extractName("加个商机ABC平台"));
        assertEquals("", ChannelMobileService.extractName("帮我新增一个商机"));
    }

    @Test
    void quotedKeywordIsRequiredForVersionLookup() {
        assertNull(ChannelMobileService.extractQuoted("把报价版本发送给客户"));
        assertEquals("某某ERP", ChannelMobileService.extractQuoted("把「某某ERP」的报价版本发送给客户"));
    }

    @Test
    void followUpSentenceIsParsedIntoMethodContentAndNextStep() {
        assertEquals(ChannelMobileService.INTENT_RECORD_FOLLOW_UP,
                ChannelMobileService.ruleIntent("记跟进：今天电话沟通了预算，下一步：周五发方案"));
        ChannelMobileService.FollowUpDraft draft = ChannelMobileService.parseFollowUp("记跟进：今天电话沟通了预算，下一步：周五发方案");
        assertEquals("phone", draft.method());
        assertEquals("今天电话沟通了预算", draft.content());
        assertEquals("周五发方案", draft.nextAction());
        assertEquals("meeting", ChannelMobileService.parseFollowUp("记一下 上门拜访了信息科").method());
        assertNull(ChannelMobileService.parseFollowUp("记一下 发了微信确认时间").nextAction());
    }
}
