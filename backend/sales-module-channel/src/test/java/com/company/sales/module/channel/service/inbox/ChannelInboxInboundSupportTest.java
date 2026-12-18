package com.company.sales.module.channel.service.inbox;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 个人随手记入站令牌的纯函数回归（十期 Batch 2）。
 *
 * <p>钉死四条不变量：明文不落库（只存 SHA-256 hex）、脱敏提示只露头 8 尾 4、
 * 手机号兼容 +86 / 0086 且非法号一律 null、入站去重消息号同分钟同文等值且总长不超过 128。
 */
class ChannelInboxInboundSupportTest {

    @Test
    void newTokenHasPrefixAndEnoughEntropy() {
        String first = ChannelInboxInboundSupport.newToken();
        String second = ChannelInboxInboundSupport.newToken();
        assertTrue(first.startsWith("cit_"), () -> "令牌必须带 cit_ 前缀：" + first);
        assertTrue(first.length() >= 40, () -> "令牌长度不足以承载 32 字节随机数：" + first.length());
        assertNotEquals(first, second, "两次生成的令牌不得相同");
        assertTrue(first.matches("^cit_[A-Za-z0-9_-]+$"), () -> "令牌只允许 URL 安全字符：" + first);
    }

    @Test
    void sha256HexIsDeterministicLowercaseAndNotPlaintext() {
        String hash = ChannelInboxInboundSupport.sha256Hex("cit_abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG");
        assertNotNull(hash);
        assertEquals(64, hash.length());
        assertTrue(hash.matches("^[0-9a-f]{64}$"), () -> "必须是 64 位小写 hex：" + hash);
        assertEquals(hash, ChannelInboxInboundSupport.sha256Hex("cit_abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG"));
        assertNotEquals("cit_abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG", hash, "摘要不得等于明文");
        // 已知向量：sha256("abc")
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                ChannelInboxInboundSupport.sha256Hex("abc"));
        assertNull(ChannelInboxInboundSupport.sha256Hex(null));
    }

    @Test
    void hintLeaksOnlyHeadAndTail() {
        String token = "cit_0123456789abcdefghijklmnopqrstuvwxyz";
        String hint = ChannelInboxInboundSupport.hint(token);
        assertEquals(token.substring(0, 8) + "..." + token.substring(token.length() - 4), hint);
        assertFalse(hint.contains("0123456789abcdef"), () -> "脱敏提示不得含中段明文：" + hint);
        assertFalse(hint.contains(token.substring(8, token.length() - 4)), () -> "脱敏提示不得含中段明文：" + hint);
        // 过短的令牌整段打码，绝不吐内容
        assertEquals("...", ChannelInboxInboundSupport.hint("cit_short"));
        assertEquals("", ChannelInboxInboundSupport.hint(null));
        assertEquals("", ChannelInboxInboundSupport.hint("   "));
    }

    @Test
    void normalizeMobileAcceptsCommonFormsAndRejectsIllegal() {
        assertEquals("13800138000", ChannelInboxInboundSupport.normalizeMobile("+86 138-0013-8000"));
        assertEquals("13800138000", ChannelInboxInboundSupport.normalizeMobile("008613800138000"));
        assertEquals("13800138000", ChannelInboxInboundSupport.normalizeMobile("8613800138000"));
        assertEquals("13800138000", ChannelInboxInboundSupport.normalizeMobile("13800138000"));
        assertNull(ChannelInboxInboundSupport.normalizeMobile("12345"));
        assertNull(ChannelInboxInboundSupport.normalizeMobile("1380013800"));
        assertNull(ChannelInboxInboundSupport.normalizeMobile("23800138000"));
        assertNull(ChannelInboxInboundSupport.normalizeMobile(null));
        assertNull(ChannelInboxInboundSupport.normalizeMobile(""));
    }

    @Test
    void tokenMsgIdIsBoundedStableAndMinuteScoped() {
        LocalDateTime minute = LocalDateTime.of(2026, 12, 16, 9, 30, 5);
        String first = ChannelInboxInboundSupport.tokenMsgId(7L, null, "刚和太仓电信王工通完电话", minute);
        String sameMinute = ChannelInboxInboundSupport.tokenMsgId(7L, null, "刚和太仓电信王工通完电话",
                minute.withSecond(59));
        String nextMinute = ChannelInboxInboundSupport.tokenMsgId(7L, null, "刚和太仓电信王工通完电话",
                minute.plusMinutes(1));
        String otherText = ChannelInboxInboundSupport.tokenMsgId(7L, null, "别的内容", minute);
        assertTrue(first.length() <= 128, () -> "去重键总长必须 <= 128，实际 " + first.length());
        assertTrue(first.startsWith("tok:7:"), () -> "去重键要能落回令牌：" + first);
        assertEquals(first, sameMinute, "同分钟同文本必须等值");
        assertNotEquals(first, nextMinute, "跨分钟必须不同（允许重复投递下一分钟）");
        assertNotEquals(first, otherText, "不同文本必须不同");
        // 平台给了消息号就用消息号：跨分钟稳定
        String withMsgId = ChannelInboxInboundSupport.tokenMsgId(7L, "ext-msg-1", "任意文本", minute);
        assertEquals(withMsgId, ChannelInboxInboundSupport.tokenMsgId(7L, "ext-msg-1", "另一段文本", minute.plusHours(3)),
                "带消息号时跨分钟、跨文本都稳定");
        assertTrue(withMsgId.length() <= 128);
        // 超长令牌编号也不撑爆 128
        assertTrue(ChannelInboxInboundSupport.tokenMsgId(9_223_372_036_854_775_807L, "x".repeat(500), "y",
                minute).length() <= 128);
    }
}
