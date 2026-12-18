package com.company.sales.module.channel.service.push;

import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.dal.dataobject.push.PushRoleGroupDO;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 角色群零金额推送的纯规则回归（十期 Batch 2）。
 *
 * <p>钉死四条铁律：群消息正文零金额 / 零渠道名 / 零项目名 / 零手机号；
 * 同一角色多人的待办按 taskId 并集去重；角色码只能是 7 个标准值；当日去重键格式固定。
 */
class ChannelPushRoleGroupTest {

    @Test
    void renderGroupTextNeverLeaksAmountProjectChannelOrMobile() {
        ChannelPushDigestService.DigestResult a = digest("本周必催回款", List.of(
                item(11L, "overdue_receivable", "逾期回款", 1L, "太仓医院信息化合同 13800138000", 14, "135000.00"),
                item(12L, "invoiced_not_received", "开票未收", 2L, "季总渠道 139-0013-9000", 3, "8800.50")));
        ChannelPushDigestService.DigestResult b = digest("超期里程碑", List.of(
                item(21L, "milestone_overdue", "里程碑超期", 3L, "无锡电信二期 13800138001", 0, "120000")));

        ChannelPushRoleGroupService.Aggregate aggregate = aggregateFor("channel_sales", 1L, a, 2L, b);
        String text = ChannelPushRoleGroupService.renderGroupText("商务跟单",
                LocalDate.of(2026, 12, 16), aggregate);

        assertEquals(3, aggregate.total);
        assertTrue(text.contains("商务跟单"), text);
        assertTrue(text.contains("共 3 件"), text);
        assertTrue(text.contains("本周必催回款 2 件"), text);
        assertTrue(text.contains("超期里程碑 1 件"), text);
        // 零金额：金额、单位与符号都不得出现
        assertFalse(text.contains("元"), text);
        assertFalse(text.contains("万"), text);
        assertFalse(text.contains("¥"), text);
        assertFalse(text.contains("135000"), text);
        assertFalse(text.contains("8800"), text);
        // 零项目名 / 零渠道名
        assertFalse(text.contains("太仓"), text);
        assertFalse(text.contains("医院信息化"), text);
        assertFalse(text.contains("季总渠道"), text);
        assertFalse(text.contains("无锡电信"), text);
        // 零手机号：正文不得出现任何 1 开头的 11 位连续数字
        assertFalse(text.matches("(?s).*1\\d{10}.*"), () -> "群消息不得出现手机号：" + text);
        assertFalse(text.contains("13800138000"), text);
        assertFalse(text.contains("13900139000"), text);
        // 零 Emoji
        assertTrue(text.chars().allMatch(c -> c < 0x1F000), text);
        assertTrue(text.contains("涉及项目 3 个"), text);
        assertTrue(text.contains("打开工作台：" + ChannelPushDigestService.link()), text);
    }

    @Test
    void taskIdsAreUnionedAndDedupedPerGroup() {
        // 两个海员（同一角色）都能看到 taskId 12 的待办：并集去重后只算 1 件
        ChannelPushDigestService.DigestResult first = digest("本周必催回款", List.of(
                item(11L, "overdue_receivable", "逾期回款", 1L, "甲", 5, "1"),
                item(12L, "overdue_receivable", "逾期回款", 1L, "乙", 4, "2")));
        ChannelPushDigestService.DigestResult second = digest("本周必催回款", List.of(
                item(12L, "overdue_receivable", "逾期回款", 1L, "乙", 4, "2"),
                item(13L, "overdue_receivable", "逾期回款", 2L, "丙", 1, "3"),
                item(13L, "overdue_receivable", "逾期回款", 2L, "丙", 1, "3")));

        ChannelPushRoleGroupService.Aggregate aggregate = aggregateFor("channel_pm", 1L, first, 2L, second);
        assertEquals(3, aggregate.total, "taskId 11 / 12 / 13 并集去重后应为 3 件（重复的 12、13 不再计数）");
        assertEquals(3, aggregate.counts.get("本周必催回款"));
        assertEquals(Set.of(1L, 2L), aggregate.opportunityIds, "涉及项目按商机编号去重");
        // 空 taskId 的待办一律跳过，避免把无主条目算进群消息
        ChannelPushRoleGroupService.Aggregate withNull = aggregateFor("channel_pm", 1L,
                digest("本周必催回款", List.of(item(null, "overdue_receivable", "逾期回款", 1L, "无主", 1, "9"))));
        assertEquals(0, withNull.total);
    }

    @Test
    void onlySevenStandardRoleCodesAreAccepted() {
        assertEquals(Set.of("channel_boss", "channel_sales_mgr", "channel_sales", "channel_pm",
                "channel_impl", "channel_dev", "channel_finance"), ChannelPushRoleGroupService.ROLES);

        ChannelPushRoleGroupService service = new ChannelPushRoleGroupService();
        ServiceException unknownRole = assertThrows(ServiceException.class,
                () -> service.save(PushRoleGroupDO.builder().roleCode("channel_admin").platform("wecom")
                        .webhookUrl("https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=x").build()));
        assertTrue(unknownRole.getMessage().contains("角色码"), unknownRole.getMessage());

        ServiceException blankRole = assertThrows(ServiceException.class,
                () -> service.save(PushRoleGroupDO.builder().roleCode("  ").platform("wecom").build()));
        assertTrue(blankRole.getMessage().contains("角色码"), blankRole.getMessage());

        ServiceException unknownPlatform = assertThrows(ServiceException.class,
                () -> service.save(PushRoleGroupDO.builder().roleCode("channel_boss").platform("qq")
                        .webhookUrl("https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=x").build()));
        assertTrue(unknownPlatform.getMessage().contains("推送平台"), unknownPlatform.getMessage());
    }

    @Test
    void dedupKeyIsScopedByGroupAndDay() {
        assertEquals("group:7:20261216", ChannelPushRoleGroupService.dedupKey(7L, LocalDate.of(2026, 12, 16)));
        assertNotEquals(ChannelPushRoleGroupService.dedupKey(7L, LocalDate.of(2026, 12, 16)),
                ChannelPushRoleGroupService.dedupKey(8L, LocalDate.of(2026, 12, 16)));
        assertNotEquals(ChannelPushRoleGroupService.dedupKey(7L, LocalDate.of(2026, 12, 16)),
                ChannelPushRoleGroupService.dedupKey(7L, LocalDate.of(2026, 12, 17)));
    }

    /** 用假的 JdbcTemplate（只回用户编号）与假的摘要服务，真实跑一遍并集去重逻辑。 */
    private static ChannelPushRoleGroupService.Aggregate aggregateFor(String roleCode, Object... digestPair) {
        ChannelPushRoleGroupService service = new ChannelPushRoleGroupService();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), eq(Long.class), any(), any()))
                .thenReturn(List.of(1L, 2L));
        ChannelPushDigestService digestService = mock(ChannelPushDigestService.class);
        when(digestService.digestFor(anyLong()))
                .thenReturn(new ChannelPushDigestService.DigestResult("", List.of(), 0));
        for (int i = 0; i < digestPair.length; i += 2) {
            when(digestService.digestFor((Long) digestPair[i]))
                    .thenReturn((ChannelPushDigestService.DigestResult) digestPair[i + 1]);
        }
        ReflectionTestUtils.setField(service, "jdbcTemplate", jdbc);
        ReflectionTestUtils.setField(service, "digestService", digestService);
        return service.aggregateForRole(roleCode);
    }

    private static ChannelPushDigestService.DigestResult digest(String title,
            List<ChannelPushDigestService.DigestItem> items) {
        return new ChannelPushDigestService.DigestResult("", List.of(
                new ChannelPushDigestService.DigestGroup("k-" + title, title, items)), items.size());
    }

    private static ChannelPushDigestService.DigestItem item(Long taskId, String kind, String label,
            Long opportunityId, String opportunityName, Integer daysLate, String amount) {
        return new ChannelPushDigestService.DigestItem(taskId, kind, label, opportunityId, opportunityName,
                LocalDate.of(2026, 12, 1), daysLate, new BigDecimal(amount));
    }
}
