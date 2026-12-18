package com.company.sales.module.channel.service.push;

import com.company.sales.module.channel.service.permission.ChannelAccessContext;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 按角色主动推送的纯规则回归（十期方向一）。
 *
 * <p>钉死三条铁律：Webhook 正文绝不带金额与渠道名（只给类型中文名 + 项目名 + 到期/逾期 + 站内链接）、
 * 纯交付关系必须剔除回款/承诺/合同三类、当日去重键格式固定。
 */
class ChannelPushDigestTest {

    @Test
    void groupKeyOnlyMapsPushedKinds() {
        assertEquals(ChannelPushDigestService.GROUP_COLLECT, ChannelPushDigestService.groupKey("overdue_receivable"));
        assertEquals(ChannelPushDigestService.GROUP_COLLECT, ChannelPushDigestService.groupKey("invoiced_not_received"));
        assertEquals(ChannelPushDigestService.GROUP_COLLECT, ChannelPushDigestService.groupKey("receivable_due_soon"));
        assertEquals(ChannelPushDigestService.GROUP_MILESTONE, ChannelPushDigestService.groupKey("milestone_overdue"));
        assertEquals(ChannelPushDigestService.GROUP_PROMISE, ChannelPushDigestService.groupKey("debt_promise_due"));
        assertEquals(ChannelPushDigestService.GROUP_CONTRACT, ChannelPushDigestService.groupKey("own_contract_unsigned"));
        assertNull(ChannelPushDigestService.groupKey("payable_due"));
        assertNull(ChannelPushDigestService.groupKey("stale_opportunity"));
        assertNull(ChannelPushDigestService.groupKey(null));
    }

    @Test
    void deliveryOnlyKeepsSkeletonButHidesMoney() {
        ChannelAccessContext.Relation delivery = ChannelAccessContext.Relation.DELIVERY_ONLY;
        assertTrue(ChannelPushDigestService.keep("milestone_overdue", delivery));
        assertFalse(ChannelPushDigestService.keep("overdue_receivable", delivery));
        assertFalse(ChannelPushDigestService.keep("invoiced_not_received", delivery));
        assertFalse(ChannelPushDigestService.keep("receivable_due_soon", delivery));
        assertFalse(ChannelPushDigestService.keep("debt_promise_due", delivery));
        assertFalse(ChannelPushDigestService.keep("own_contract_unsigned", delivery));
        // 商务 / 财务关系一律放行
        assertTrue(ChannelPushDigestService.keep("overdue_receivable", ChannelAccessContext.Relation.COMMERCIAL));
        assertTrue(ChannelPushDigestService.keep("own_contract_unsigned", ChannelAccessContext.Relation.FINANCE));
    }

    @Test
    void dedupKeyAndLinkAreStable() {
        assertEquals("digest:7:20261215",
                ChannelPushDigestService.dedupKey(7L, LocalDate.of(2026, 12, 15)));
        assertEquals("/channel/workbench", ChannelPushDigestService.link());
    }

    @Test
    void renderTextNeverLeaksAmountOrChannel() {
        ChannelPushDigestService.DigestItem late = new ChannelPushDigestService.DigestItem(
                11L, "overdue_receivable", "逾期回款", 1L, "太仓医院信息化",
                LocalDate.of(2026, 12, 1), 14, new BigDecimal("135000.00"));
        ChannelPushDigestService.DigestItem due = new ChannelPushDigestService.DigestItem(
                12L, "milestone_overdue", "里程碑超期", 1L, "太仓医院信息化",
                LocalDate.of(2026, 12, 20), 0, new BigDecimal("88.50"));
        List<ChannelPushDigestService.DigestGroup> groups = List.of(
                new ChannelPushDigestService.DigestGroup(ChannelPushDigestService.GROUP_COLLECT, "本周必催回款", List.of(late)),
                new ChannelPushDigestService.DigestGroup(ChannelPushDigestService.GROUP_MILESTONE, "超期里程碑", List.of(due)));
        String text = ChannelPushDigestService.renderText(LocalDate.of(2026, 12, 15), groups);
        assertTrue(text.contains("逾期回款"));
        assertTrue(text.contains("太仓医院信息化"));
        assertTrue(text.contains("已逾期 14 天"));
        assertTrue(text.contains("2026-12-20 到期"));
        assertTrue(text.contains("打开工作台：/channel/workbench"));
        // 金额（含小数）绝不出现在 Webhook 正文里
        assertFalse(text.contains("135000"));
        assertFalse(text.contains("135,000"));
        assertFalse(text.contains("88.50"));
        // 零 Emoji
        assertTrue(text.chars().allMatch(c -> c < 0x1F000));
    }

    @Test
    void renderTextSaysNothingWhenEmpty() {
        String text = ChannelPushDigestService.renderText(LocalDate.of(2026, 12, 15), List.of());
        assertTrue(text.contains("今天没有要提醒的待办"));
        assertFalse(text.contains("/channel/workbench"));
    }
}
