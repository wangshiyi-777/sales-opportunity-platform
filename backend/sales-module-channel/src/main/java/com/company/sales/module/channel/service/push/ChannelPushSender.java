package com.company.sales.module.channel.service.push;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.dal.dataobject.push.PushEndpointDO;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 渠道主动推送发送器（企微 / 钉钉 / 飞书）。
 *
 * <p>安全边界：只允许 https，且主机必须在白名单内（官方域名 + 配置项补充），
 * 避免 Webhook 被填成内网地址后拿来做 SSRF 探测。
 *
 * <p>正文一律为纯文本 / 轻量 markdown，零 Emoji；金额、渠道名、客户电话不得出现在这里（由调用方保证）。
 */
@Component
public class ChannelPushSender {

    private static final Set<String> OFFICIAL_HOSTS = Set.of(
            "qyapi.weixin.qq.com", "open.feishu.cn", "open.larksuite.com", "oapi.dingtalk.com");
    /** 企微 markdown 单条上限 4096 字节，留出余量 */
    private static final int MAX_BYTES = 3800;

    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    /** 允许额外放行的主机（逗号分隔），供私有化部署的飞书/企微网关使用 */
    @Value("${channel.push.extra-hosts:}")
    private String extraHosts;

    /** 发送结果 */
    public record SendResult(boolean ok, String message) {
    }

    /**
     * 按端点平台发送一条文本。
     *
     * @param endpoint 端点（webhookUrl / signSecret 已被解密为明文）
     * @param text     正文（纯文本，禁止金额与客户信息）
     */
    public SendResult send(PushEndpointDO endpoint, String text) {
        if (endpoint == null) {
            return new SendResult(false, "推送端点不存在");
        }
        String url = StrUtil.trimToNull(endpoint.getWebhookUrl());
        if (url == null) {
            return new SendResult(false, "Webhook 地址为空");
        }
        if (!allowed(url)) {
            return new SendResult(false, "Webhook 必须是 https 且主机在白名单内");
        }
        String body = StrUtil.maxLength(text == null ? "" : text, MAX_BYTES);
        try {
            String target = switch (StrUtil.blankToDefault(endpoint.getPlatform(), "")) {
                case "wecom" -> url;
                case "dingtalk" -> dingtalkUrl(url, endpoint.getSignSecret());
                case "feishu" -> feishuUrl(url, endpoint.getSignSecret());
                default -> null;
            };
            if (target == null) {
                return new SendResult(false, "不支持的推送平台");
            }
            String payload = switch (endpoint.getPlatform()) {
                case "wecom" -> "{\"msgtype\":\"markdown\",\"markdown\":{\"content\":\""
                        + escape(body) + "\"}}";
                case "dingtalk" -> "{\"msgtype\":\"markdown\",\"markdown\":{\"title\":\"经营待办提醒\",\"text\":\""
                        + escape(body) + "\"}}";
                default -> "{\"msg_type\":\"text\",\"content\":{\"text\":\"" + escape(body) + "\"}}";
            };
            HttpRequest request = HttpRequest.newBuilder(URI.create(target))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return judge(response.statusCode(), response.body());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return new SendResult(false, "推送被中断");
        } catch (Exception error) {
            return new SendResult(false, "推送失败：" + StrUtil.maxLength(error.getClass().getSimpleName(), 60));
        }
    }

    /** 各平台成功判定：HTTP 200 且业务码 ok / errcode=0 */
    private static SendResult judge(int status, String body) {
        if (status < 200 || status >= 300) {
            return new SendResult(false, "HTTP " + status);
        }
        String lower = body == null ? "" : body.toLowerCase(Locale.ROOT);
        boolean ok = lower.contains("\"errcode\":0") || lower.contains("\"code\":0") || lower.contains("\"status_code\":0");
        return ok ? new SendResult(true, "已发送") : new SendResult(false, "平台返回非成功：" + StrUtil.maxLength(body, 120));
    }

    /** 供保存前预校验 Webhook（https + 主机白名单），与发送时判定同一口径。 */
    public boolean allowedHost(String url) {
        return allowed(url);
    }

    private boolean allowed(String url) {
        try {
            URI uri = URI.create(url);
            if (!"https".equalsIgnoreCase(uri.getScheme())) {
                return false;
            }
            String host = uri.getHost();
            if (host == null) {
                return false;
            }
            String lower = host.toLowerCase(Locale.ROOT);
            if (OFFICIAL_HOSTS.contains(lower)) {
                return true;
            }
            for (String extra : extras()) {
                if (lower.equals(extra) || lower.endsWith("." + extra)) {
                    return true;
                }
            }
            return false;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private Set<String> extras() {
        Set<String> hosts = new LinkedHashSet<>();
        if (StrUtil.isBlank(extraHosts)) {
            return hosts;
        }
        for (String part : extraHosts.split(",")) {
            String host = StrUtil.trimToNull(part);
            if (host != null) {
                hosts.add(host.toLowerCase(Locale.ROOT));
            }
        }
        return hosts;
    }

    /** 钉钉加签：sign = urlEncode(base64(HmacSHA256(secret, timestamp + "\n" + secret))) */
    private static String dingtalkUrl(String url, String secret) {
        if (StrUtil.isBlank(secret)) {
            return url;
        }
        long timestamp = System.currentTimeMillis();
        String raw = timestamp + "\n" + secret;
        String sign = URLEncoder.encode(hmacBase64(secret, raw), StandardCharsets.UTF_8);
        String sep = url.contains("?") ? "&" : "?";
        return url + sep + "timestamp=" + timestamp + "&sign=" + sign;
    }

    /** 飞书加签：sign = base64(HmacSHA256(timestamp + "\n" + secret, "")) */
    private static String feishuUrl(String url, String secret) {
        if (StrUtil.isBlank(secret)) {
            return url;
        }
        long timestamp = System.currentTimeMillis() / 1000;
        String sign = hmacBase64(timestamp + "\n" + secret, "");
        String sep = url.contains("?") ? "&" : "?";
        return url + sep + "timestamp=" + timestamp + "&sign=" + URLEncoder.encode(sign, StandardCharsets.UTF_8);
    }

    private static String hmacBase64(String key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception error) {
            throw new IllegalStateException("签名失败", error);
        }
    }

    /** JSON 字符串转义（正文只含中文、数字与换行） */
    private static String escape(String text) {
        StringBuilder sb = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }
}
