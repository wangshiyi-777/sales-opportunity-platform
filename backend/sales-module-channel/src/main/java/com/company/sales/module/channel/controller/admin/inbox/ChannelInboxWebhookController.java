package com.company.sales.module.channel.controller.admin.inbox;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.inbox.ChannelInboxService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import jakarta.annotation.security.PermitAll;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

/**
 * 企微 / 钉钉 / 飞书机器人入站 Webhook（二期 §2.1，预留即插即用）。
 *
 * <p>日后启用任一平台只需在系统配置里填密钥，无需改代码。三个平台的消息体字段差异很大，
 * 这里只做「验签 + 抽取纯文本/附件 + 写进待确认收件箱」，拆解仍走同一套 AI。
 *
 * <p>安全：路径不要求登录态，但必须带签名头 {@code X-Channel-Signature}
 * （= sha256(platform + timestamp + secret)），且按 {@code externalMsgId} 幂等去重。
 */
@Tag(name = "机器人入站 - 随手丢 Webhook")
@RestController
@RequestMapping("/channel/inbox/webhook")
public class ChannelInboxWebhookController {

    @Resource
    private ChannelInboxService inboxService;
    @Resource
    private JdbcTemplate jdbcTemplate;

    /** 允许的时钟偏差（重放窗口） */
    private static final long MAX_SKEW_SECONDS = 300;

    /** 时间戳必须在 ±5 分钟内（秒或毫秒均可） */
    private static boolean isFresh(String timestamp) {
        try {
            long value = Long.parseLong(timestamp.trim());
            // 毫秒时间戳比 1e12 大
            long seconds = value > 1_000_000_000_000L ? value / 1000 : value;
            long now = java.time.Instant.now().getEpochSecond();
            return Math.abs(now - seconds) <= MAX_SKEW_SECONDS;
        } catch (NumberFormatException invalid) {
            return false;
        }
    }

    /** 常量时间比较，避免按签名前缀逐字节泄露 */
    private static boolean constantTimeEquals(String a, String b) {
        return java.security.MessageDigest.isEqual(
                a.toLowerCase(java.util.Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.UTF_8),
                b.toLowerCase(java.util.Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /** 每个平台一个密钥；都没配时接口整体关闭 */
    @Value("${channel.inbox.webhook-secret:}")
    private String webhookSecret;

    /** 机器人消息以哪个系统账号落库（默认 admin=1；可配） */
    @Value("${channel.inbox.webhook-user-id:1}")
    private Long webhookUserId;

    @PostMapping("/{platform}")
    @PermitAll  // 机器人回调无登录态：由 X-Channel-Signature 验签把关
    @Operation(summary = "机器人消息入站（wecom / dingtalk / feishu）")
    @Parameter(name = "platform", description = "平台标识", required = true)
    public CommonResult<Map<String, Object>> receive(
            @PathVariable("platform") String platform,
            @RequestHeader(value = "X-Channel-Signature", required = false) String signature,
            @RequestHeader(value = "X-Channel-Timestamp", required = false) String timestamp,
            @RequestBody Map<String, Object> payload) {
        if (!List.of("wecom", "dingtalk", "feishu").contains(platform)) {
            return CommonResult.error(400, "不支持的平台：" + platform);
        }
        if (StrUtil.isBlank(webhookSecret)) {
            // 没配密钥就整体关闭，避免被外部任意调用写脏数据
            return CommonResult.error(503, "机器人入站未启用");
        }
        // 四期（P-20）：
        //  ① 签名原来只覆盖 platform + timestamp，**不覆盖消息体**——中间人可替换 payload 仍验签通过；
        //  ② timestamp 可空，且不校验时效，重放录下的请求永远有效；
        //  ③ 普通字符串比较不是常量时间。
        if (StrUtil.isBlank(timestamp) || !isFresh(timestamp)) {
            return CommonResult.error(401, "请求已过期");
        }
        String body;
        try {
            body = com.company.sales.framework.common.util.json.JsonUtils.toJsonString(payload);
        } catch (RuntimeException error) {
            return CommonResult.error(400, "消息体无法解析");
        }
        String expected = SecureUtil.sha256(platform + timestamp + body + webhookSecret);
        if (!constantTimeEquals(expected, StrUtil.nullToDefault(signature, ""))) {
            return CommonResult.error(401, "签名校验失败");
        }

        String text = extractText(payload);
        String msgId = extractMsgId(payload);
        if (StrUtil.isNotBlank(msgId)) {
            Integer exists = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM channel_inbox_item WHERE tenant_id=? AND external_msg_id=?",
                    Integer.class, ChannelTenantContext.tenantId(), msgId);
            if (exists != null && exists > 0) {
                return success(Map.of("duplicate", true));
            }
        }
        if (StrUtil.isBlank(text)) {
            return CommonResult.error(400, "没识别到文字内容");
        }

        // 机器人消息没有登录用户：临时以配置的系统账号身份写入
        var result = inboxService.submitAsUser(new ChannelInboxService.SubmitRequest(
                text, null, platform, msgId), webhookUserId);
        return success(Map.of("inboxId", result.get("id"), "duplicate", false));
    }

    /** 三个平台抽取纯文本的常见位置 */
    private static String extractText(Map<String, Object> payload) {
        for (String key : List.of("text", "content", "message", "msg")) {
            Object value = payload.get(key);
            if (value instanceof String s && StrUtil.isNotBlank(s)) {
                return s;
            }
            if (value instanceof Map<?, ?> map) {
                Object inner = map.get("content");
                if (inner instanceof String s && StrUtil.isNotBlank(s)) {
                    return s;
                }
            }
        }
        return null;
    }

    private static String extractMsgId(Map<String, Object> payload) {
        for (String key : List.of("msgId", "msg_id", "messageId", "message_id", "eventId", "event_id")) {
            Object value = payload.get(key);
            if (value != null) {
                return String.valueOf(value);
            }
        }
        return null;
    }
}
