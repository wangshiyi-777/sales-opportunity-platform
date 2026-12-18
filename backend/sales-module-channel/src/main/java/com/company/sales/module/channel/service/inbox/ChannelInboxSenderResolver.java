package com.company.sales.module.channel.service.inbox;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 入站 Webhook 发送人手机号映射（十期 Batch 2）。
 *
 * <p>通用机器人入站默认以配置的 {@code webhookUserId} 落库，这样所有人投进来的东西都记在同一个账号名下。
 * 若消息体带了发送人手机号，则按手机号反查本租户有效用户：
 * 唯一命中且具备 {@code channel:inbox:create} → 记为本人；唯一命中但无权 / 查无此人 / 命中多人 / 无手机号
 * → 回落到 {@code webhookUserId}，并把判定枚举写进 {@code sender_resolve} 供后续排查。
 *
 * <p>安全：只落库与打印枚举，绝不把手机号写进日志或返回值。
 */
@Service
public class ChannelInboxSenderResolver {

    /** 无手机号时的兜底来源标记 */
    public static final String FALLBACK = "fallback";
    public static final String MOBILE_MATCHED = "mobile_matched";
    public static final String MOBILE_NO_PERM = "mobile_no_perm";
    public static final String MOBILE_NONE = "mobile_none";
    public static final String MOBILE_AMBIGUOUS = "mobile_ambiguous";

    private static final String PERMISSION_INBOX_CREATE = "channel:inbox:create";

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    /** 解析结果：落库用户与判定枚举。 */
    public record Resolved(Long userId, String senderResolve) {
    }

    /**
     * 从消息体抽取手机号并判断归属。
     *
     * @param payload        消息体（Map）
     * @param webhookUserId  兜底系统账号
     * @return 落库用户与枚举；用户永远非空（最差回落到 webhookUserId）
     */
    public Resolved resolve(Map<String, Object> payload, Long webhookUserId) {
        String mobile = extractMobile(payload);
        if (mobile == null) {
            return new Resolved(webhookUserId, FALLBACK);
        }
        List<Long> ids = jdbcTemplate.queryForList(
                "SELECT id FROM system_users WHERE tenant_id=? AND deleted=0 AND status=0 AND mobile=? LIMIT 2",
                Long.class, ChannelTenantContext.tenantId(), mobile);
        if (ids.isEmpty()) {
            return new Resolved(webhookUserId, MOBILE_NONE);
        }
        if (ids.size() > 1) {
            return new Resolved(webhookUserId, MOBILE_AMBIGUOUS);
        }
        Long userId = ids.get(0);
        if (!businessGuard.hasPermission(userId, PERMISSION_INBOX_CREATE)) {
            return new Resolved(webhookUserId, MOBILE_NO_PERM);
        }
        return new Resolved(userId, MOBILE_MATCHED);
    }

    /** 依次尝试 senderMobile / sender_mobile / mobile / from.mobile，归一后返回合法手机号或 null。 */
    public static String extractMobile(Map<String, Object> payload) {
        if (payload == null) {
            return null;
        }
        for (String key : List.of("senderMobile", "sender_mobile", "mobile")) {
            String normalized = ChannelInboxInboundSupport.normalizeMobile(StrUtil.toStringOrNull(payload.get(key)));
            if (normalized != null) {
                return normalized;
            }
        }
        Object from = payload.get("from");
        if (from instanceof Map<?, ?> map) {
            return ChannelInboxInboundSupport.normalizeMobile(StrUtil.toStringOrNull(map.get("mobile")));
        }
        return null;
    }
}
