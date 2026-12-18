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
import com.company.sales.framework.tenant.core.context.TenantContextHolder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;

import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

/**
 * 企微 / 钉钉 / 飞书机器人入站 Webhook（二期 §2.1，预留即插即用）。
 *
 * <p>日后启用任一平台只需在系统配置里填密钥，无需改代码。三个平台的消息体字段差异很大，
 * 这里只做「验签 + 抽取纯文本/附件 + 写进待确认收件箱」，拆解仍走同一套 AI。
 *
 * <p>安全：路径不要求登录态，但必须带签名头 {@code X-Channel-Signature}（
 * = sha256(platform + timestamp + tenantId + 原始请求字节 + secret)），且按 {@code externalMsgId} 幂等去重。
 * 租户号 {@code X-Channel-Tenant} 已纳入签名覆盖范围，不能再由客户端随意切换租户；
 * 验签使用原始请求字节而非重序列化 JSON，避免与平台原生签名口径不一致。
 */
@Tag(name = "机器人入站 - 随手丢 Webhook")
@RestController
@RequestMapping("/channel/inbox/webhook")
public class ChannelInboxWebhookController {

    @Resource
    private ChannelInboxService inboxService;
    @Resource
    private JdbcTemplate jdbcTemplate;
    /** 十期 Batch 2：按发送人手机号映射到本租户用户，解析不到回落到配置的系统账号 */
    @Resource
    private com.company.sales.module.channel.service.inbox.ChannelInboxSenderResolver senderResolver;

    /** 允许的时钟偏差（重放窗口） */
    private static final long MAX_SKEW_SECONDS = 300;

    /** 入站消息体上限：机器人推送的文本/附件元数据远小于此，超限直接拒收，避免大包打满内存 */
    private static final int MAX_BODY_BYTES = 1024 * 1024;

    /** 有界读取请求体：超过上限返回 null（调用方按 413 处理），防止 chunked 无 Content-Length 时无界读。 */
    private static byte[] readBodyBounded(java.io.InputStream in, int max) throws java.io.IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            if (out.size() + read > max) {
                return null;
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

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
            @RequestHeader(value = "X-Channel-Tenant", required = false) String tenantHeader,
            HttpServletRequest request) {
        if (!List.of("wecom", "dingtalk", "feishu").contains(platform)) {
            return CommonResult.error(400, "不支持的平台：" + platform);
        }
        if (StrUtil.isBlank(webhookSecret)) {
            // 没配密钥就整体关闭，避免被外部任意调用写脏数据
            return CommonResult.error(503, "机器人入站未启用");
        }
        // 四期（P-20）/ R6-06：
        //  ① 签名覆盖 platform + timestamp + **租户号** + **原始请求字节** + secret，替换 payload 或切换租户都无法验签通过；
        //  ② timestamp 必须非空且在重放窗口内；
        //  ③ 常量时间比较，避免按签名前缀逐字节泄露。
        if (StrUtil.isBlank(timestamp) || !isFresh(timestamp)) {
            return CommonResult.error(401, "请求已过期");
        }
        // R6-06 收尾：只收 JSON，并限制请求体大小，避免任意大包打满内存。
        String contentType = request.getContentType();
        if (contentType == null || !contentType.toLowerCase(java.util.Locale.ROOT).contains("application/json")) {
            return CommonResult.error(415, "只接受 application/json");
        }
        byte[] rawBody;
        try {
            // 先看 Content-Length 快速拒绝超大包；再用有界读取兜底（防 chunked 无 Content-Length）
            long declared = request.getContentLengthLong();
            if (declared > MAX_BODY_BYTES) {
                return CommonResult.error(413, "消息体过大");
            }
            rawBody = readBodyBounded(request.getInputStream(), MAX_BODY_BYTES);
        } catch (java.io.IOException error) {
            return CommonResult.error(400, "消息体读取失败");
        }
        if (rawBody == null) {
            return CommonResult.error(413, "消息体过大");
        }
        long tenantId = 0L;
        if (StrUtil.isNotBlank(tenantHeader)) {
            try {
                tenantId = Long.parseLong(tenantHeader.trim());
            } catch (NumberFormatException invalid) {
                return CommonResult.error(400, "租户号格式错误");
            }
        }
        // 用原始请求字节验签，避免重序列化导致与平台原生签名不一致
        byte[] signBase = (platform + timestamp + tenantId).getBytes(StandardCharsets.UTF_8);
        byte[] expectedBytes;
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            digest.update(signBase);
            digest.update(rawBody);
            digest.update(webhookSecret.getBytes(StandardCharsets.UTF_8));
            expectedBytes = digest.digest();
        } catch (java.security.NoSuchAlgorithmException error) {
            return CommonResult.error(500, "签名算法不可用");
        }
        String expected = cn.hutool.core.util.HexUtil.encodeHexStr(expectedBytes);
        if (!constantTimeEquals(expected, StrUtil.nullToDefault(signature, ""))) {
            return CommonResult.error(401, "签名校验失败");
        }
        Map<String, Object> payload;
        try {
            payload = com.company.sales.framework.common.util.json.JsonUtils.parseObject(
                    new String(rawBody, StandardCharsets.UTF_8), Map.class);
            if (payload == null) {
                payload = Map.of();
            }
        } catch (RuntimeException error) {
            return CommonResult.error(400, "消息体无法解析");
        }

        String text = extractText(payload);
        String msgId = extractMsgId(payload);
        // 验签通过后按签进签名的租户号落库（不再是 channel 请求头里的任意值）
        Long previousTenant = TenantContextHolder.getTenantId();
        TenantContextHolder.setTenantId(tenantId);
        try {
            if (StrUtil.isBlank(text)) {
                return CommonResult.error(400, "没识别到文字内容");
            }
            // 十期 Batch 2：消息体带发送人手机号时，按手机号映射到本租户有效且有权投递的用户；
            // 解析不到就回落到配置的系统账号，并把判定枚举写进 sender_resolve（只落枚举，不落手机号）。
            com.company.sales.module.channel.service.inbox.ChannelInboxSenderResolver.Resolved resolved =
                    senderResolver.resolve(payload, webhookUserId);
            // R6-07：不再「先查后插」——交给 submitAsUserClaiming 先以 external_msg_id 原子抢占占位再解析，
            // 撞 uk_inbox_external_msg 直接返回已处理（duplicate=true），不会跑完 AI 再报 500 引平台重投。
            Map<String, Object> result;
            try {
                result = inboxService.submitAsUserClaiming(new ChannelInboxService.SubmitRequest(
                        text, null, platform, msgId), resolved.userId());
            } catch (com.company.sales.framework.common.exception.ServiceException parseFailed) {
                // 解析失败时占位已置 failed 并软删（释放去重键），返回 503 让平台按退避重投；本次不落脏数据
                return CommonResult.error(503, "消息暂时无法解析，请稍后重试");
            }
            boolean duplicate = Boolean.TRUE.equals(result.get("duplicate"));
            Object inboxId = result.get("id");
            if (!duplicate && inboxId instanceof Number id) {
                jdbcTemplate.update("UPDATE channel_inbox_item SET sender_resolve=?"
                                + " WHERE id=? AND tenant_id=? AND deleted=0",
                        resolved.senderResolve(), id.longValue(), tenantId);
            }
            return success(Map.of("inboxId", inboxId == null ? "" : inboxId, "duplicate", duplicate));
        } finally {
            TenantContextHolder.setTenantId(previousTenant);
        }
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
