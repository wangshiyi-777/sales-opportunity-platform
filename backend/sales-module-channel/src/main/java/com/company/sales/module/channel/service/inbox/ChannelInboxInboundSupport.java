package com.company.sales.module.channel.service.inbox;

import cn.hutool.core.util.StrUtil;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * 个人随手记入站令牌的纯静态工具：令牌生成、SHA-256 摘要、脱敏提示、手机号归一、去重消息号、引导示例。
 *
 * <p>所有方法均为纯函数，便于单测钉死「明文不落库」「去重键稳定」「手机号兼容 +86 / 0086」等不变量。
 * 严禁在日志 / 异常中输出明文令牌或手机号；本类不自带日志。
 */
public final class ChannelInboxInboundSupport {

    /** 令牌前缀：便于人眼识别，也便于接口只认 Authorization: Bearer cit_xxx */
    private static final String TOKEN_PREFIX = "cit_";

    /** 32 字节随机数 Base64URL 无填充，恰好 43 个字符 */
    private static final int TOKEN_BYTES = 32;

    private static final SecureRandom RANDOM = new SecureRandom();

    private static final DateTimeFormatter MINUTE = DateTimeFormatter.ofPattern("yyyyMMddHHmm");

    private ChannelInboxInboundSupport() {
    }

    /** 生成明文令牌：{@code cit_} + 32 字节 SecureRandom Base64URL（无填充）。 */
    public static String newToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return TOKEN_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** SHA-256(明文) 的 64 位小写 hex。 */
    public static String sha256Hex(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 不可用", error);
        }
    }

    /** 脱敏提示：前 8 位 + "..." + 后 4 位；令牌短于 13 位时整体打码，绝不吐中段。 */
    public static String hint(String token) {
        if (StrUtil.isBlank(token)) {
            return "";
        }
        String value = token.trim();
        if (value.length() <= 12) {
            return "...";
        }
        return value.substring(0, 8) + "..." + value.substring(value.length() - 4);
    }

    /**
     * 手机号归一：去非数字、去开头 0086 / 86（后接 11 位时），严格匹配 {@code ^1\d{10}$}。
     *
     * <p>兼容 {@code +86 138-0013-8000}、{@code 008613800138000}、{@code 8613800138000}；
     * 不合规返回 {@code null}（绝不猜测）。
     */
    public static String normalizeMobile(String raw) {
        if (StrUtil.isBlank(raw)) {
            return null;
        }
        String digits = raw.replaceAll("\\D", "");
        if (digits.startsWith("0086") && digits.length() > 4) {
            digits = digits.substring(4);
        }
        if (digits.startsWith("86") && digits.length() > 2 && (digits.length() - 2) == 11) {
            digits = digits.substring(2);
        }
        return digits.matches("^1\\d{10}$") ? digits : null;
    }

    /**
     * 入站去重消息号：{@code tok:} + tokenId + {@code :} + 摘要前 40 位。
     *
     * <p>摘要来源：消息号非空取消息号，否则取「原文 + 当前分钟」，保证同分钟同文等值、跨分钟不同。
     * 总长永远 {@code <= 128}（{@code tok:} + 20 位 + 1 + 40）。
     */
    public static String tokenMsgId(Long tokenId, String msgId, String text, LocalDateTime now) {
        String basis = StrUtil.isNotBlank(msgId)
                ? msgId
                : StrUtil.nullToDefault(text, "") + (now == null ? "" : now.format(MINUTE));
        String hash = StrUtil.nullToDefault(sha256Hex(basis), "");
        String digest = hash.length() > 40 ? hash.substring(0, 40) : hash;
        return "tok:" + tokenId + ":" + digest;
    }

    /** 手机快捷指令引导：安全占位的 curl 示例与操作步骤（严禁含真实密钥）。 */
    public static Sample renderSamples(String endpointUrl) {
        String url = StrUtil.blankToDefault(endpointUrl, "https://<你的域名>/admin-api/channel/inbox/token-in");
        String curl = "curl -X POST '" + url + "'"
                + " -H 'Authorization: Bearer cit_你的令牌'"
                + " -H 'Content-Type: application/json'"
                + " -d '{\"text\":\"刚和太仓电信王工通完电话，下周确认合同\"}'";
        List<String> steps = new ArrayList<>();
        steps.add("打开手机「快捷指令」App，新建一个快捷指令");
        steps.add("添加「文本」动作，把要记的内容填进去");
        steps.add("添加「获取 URL 内容」动作，方法选 POST");
        steps.add("URL 填本页显示的入站地址，请求头加 Authorization: Bearer 你的令牌");
        steps.add("请求体选 JSON，键填 text，值插入上一步的文本");
        steps.add("保存后，在分享菜单或主屏一键投递，内容会进待确认收件箱");
        return new Sample(curl, steps);
    }

    /** 引导示例：curl 与手机快捷指令步骤。 */
    public record Sample(String curlSample, List<String> shortcutSteps) {
    }
}
