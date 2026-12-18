package com.company.sales.module.channel.service.inbox;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.framework.common.exception.enums.GlobalErrorCodeConstants;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.framework.ratelimiter.core.redis.RateLimiterRedisDAO;
import com.company.sales.framework.tenant.core.context.TenantContextHolder;
import com.company.sales.module.channel.dal.dataobject.inbox.InboxTokenDO;
import com.company.sales.module.channel.dal.mysql.inbox.InboxTokenMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.VERSION_CONFLICT;

/**
 * 个人随手记入站令牌（十期 Batch 2）。
 *
 * <p>业务规则：一人一条，明文只在「生成 / 重置」当次回传，之后库里只有 SHA-256 摘要与脱敏提示。
 * 手机快捷指令带 {@code Authorization: Bearer cit_xxx} 调 {@code POST /channel/inbox/token-in}，
 * 后端把投递人认定为令牌持有人本人，入待确认收件箱。
 *
 * <p>安全边界：令牌无效 / 停用 / 持有人被停用 / 无 {@code channel:inbox:create} 一律统一返回 401
 * 「令牌无效或已停用」，不做状态枚举；日志与异常绝不输出明文令牌或手机号。
 */
@Service
public class ChannelInboxTokenService {

    /** 入站消息体上限：个人随手记只是几句话，超限直接拒收，避免大包打满内存 */
    private static final int MAX_BODY_BYTES = 64 * 1024;

    /** 令牌级二次限流：同一令牌 60 秒内最多 20 次（另有按 IP 的接口级限流） */
    private static final int TOKEN_RATE_COUNT = 20;
    private static final int TOKEN_RATE_SECONDS = 60;

    private static final String PERMISSION_INBOX_CREATE = "channel:inbox:create";

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private InboxTokenMapper tokenMapper;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelInboxService inboxService;
    /** 令牌级二次限流：无 Redis 时（本地 / 单测）允许缺失，接口级 IP 限流仍在 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private RateLimiterRedisDAO rateLimiterRedisDAO;

    /** 入站地址（手机快捷指令示例用）；未配置时给站内默认路径 */
    @Value("${channel.inbox.token-endpoint:}")
    private String tokenEndpoint;

    /** 我的令牌现状：绝不返回 tokenHash，明文只在 reset 当次回传。 */
    public Map<String, Object> mine(Long userId) {
        InboxTokenDO row = tokenMapper.selectByUserId(userId);
        Map<String, Object> view = new LinkedHashMap<>();
        if (row == null) {
            view.put("exists", false);
            view.put("enabled", false);
            view.put("hint", null);
            view.put("lastUsedTime", null);
            view.put("useCount", 0);
            view.put("lockVersion", 0);
            return view;
        }
        view.put("exists", true);
        view.put("enabled", Boolean.TRUE.equals(row.getEnabled()));
        view.put("hint", row.getTokenHint());
        view.put("lastUsedTime", row.getLastUsedTime());
        view.put("useCount", row.getUseCount() == null ? 0 : row.getUseCount());
        view.put("lockVersion", row.getLockVersion() == null ? 0 : row.getLockVersion());
        return view;
    }

    /**
     * 生成 / 重置：旧令牌立即失效，新的明文只在本次响应里出现。
     *
     * <p>无记录则插入；已有则走 lock_version 乐观锁条件更新，影响行数不是 1 抛 {@code VERSION_CONFLICT}。
     */
    public Map<String, Object> reset(Long userId, Integer lockVersion) {
        String token = ChannelInboxInboundSupport.newToken();
        String hash = ChannelInboxInboundSupport.sha256Hex(token);
        String hint = ChannelInboxInboundSupport.hint(token);
        Long tenant = ChannelTenantContext.tenantId();
        InboxTokenDO current = tokenMapper.selectByUserId(userId);
        int nextVersion;
        if (current == null) {
            InboxTokenDO created = InboxTokenDO.builder()
                    .userId(userId)
                    .tokenHash(hash)
                    .tokenHint(hint)
                    .enabled(Boolean.TRUE)
                    .useCount(0)
                    .lockVersion(0)
                    .build();
            tokenMapper.insert(created);
            nextVersion = 0;
        } else {
            int expected = businessGuard.version(lockVersion, current.getLockVersion());
            int updated = jdbcTemplate.update("UPDATE channel_inbox_token SET token_hash=?, token_hint=?, enabled=b'1',"
                            + " lock_version=lock_version+1, updater=?, update_time=NOW()"
                            + " WHERE id=? AND lock_version=? AND tenant_id=? AND deleted=0",
                    hash, hint, String.valueOf(userId), current.getId(), expected, tenant);
            if (updated != 1) {
                throw exception(VERSION_CONFLICT);
            }
            nextVersion = expected + 1;
        }
        String endpoint = endpointUrl();
        ChannelInboxInboundSupport.Sample sample = ChannelInboxInboundSupport.renderSamples(endpoint);
        Map<String, Object> issued = new LinkedHashMap<>();
        issued.put("token", token);
        issued.put("hint", hint);
        issued.put("endpointUrl", endpoint);
        issued.put("curlSample", sample.curlSample());
        issued.put("shortcutSteps", sample.shortcutSteps());
        issued.put("lockVersion", nextVersion);
        return issued;
    }

    /** 停用：保留记录但拒绝投递，同样走乐观锁。 */
    public void disable(Long userId, Integer lockVersion) {
        Long tenant = ChannelTenantContext.tenantId();
        InboxTokenDO current = tokenMapper.selectByUserId(userId);
        if (current == null) {
            throw exception(VERSION_CONFLICT);
        }
        int expected = businessGuard.version(lockVersion, current.getLockVersion());
        int updated = jdbcTemplate.update("UPDATE channel_inbox_token SET enabled=b'0', lock_version=lock_version+1,"
                        + " updater=?, update_time=NOW()"
                        + " WHERE id=? AND lock_version=? AND tenant_id=? AND deleted=0",
                String.valueOf(userId), current.getId(), expected, tenant);
        if (updated != 1) {
            throw exception(VERSION_CONFLICT);
        }
    }

    /**
     * 免登录入站：解析令牌 → 限流 → 校验用户与权限 → 以持有人身份投递。
     *
     * <p>不返回任何明文令牌或手机号；失败一律 401（限流 429、参数 400 除外），避免状态枚举。
     */
    public Map<String, Object> authenticateAndConsume(HttpServletRequest request) {
        String token = extractBearerToken(request);
        if (token == null) {
            throw new ServiceException(401, "令牌无效或已停用");
        }
        String hash = ChannelInboxInboundSupport.sha256Hex(token);
        // 跨租户按 hash 反查：这里走原生 SQL，不受 MyBatis 租户拦截器影响；命中行自带 tenant_id。
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, user_id, tenant_id FROM channel_inbox_token"
                        + " WHERE token_hash=? AND deleted=0 AND enabled=b'1' LIMIT 1", hash);
        if (rows.isEmpty()) {
            throw new ServiceException(401, "令牌无效或已停用");
        }
        Map<String, Object> row = rows.get(0);
        Long tokenId = number(row.get("id"));
        Long userId = number(row.get("user_id"));
        Long tenantId = number(row.get("tenant_id"));
        if (tokenId == null || userId == null || tenantId == null) {
            throw new ServiceException(401, "令牌无效或已停用");
        }
        acquireTokenRate(tokenId);
        byte[] rawBody = readBodyBounded(request);
        String text = extractText(rawBody);
        String msgId = extractMsgId(rawBody);
        if (StrUtil.isBlank(text)) {
            throw new ServiceException(400, "内容不能为空");
        }
        Long previousTenant = TenantContextHolder.getTenantId();
        Boolean previousIgnore = TenantContextHolder.isIgnore();
        TenantContextHolder.setTenantId(tenantId);
        TenantContextHolder.setIgnore(false);
        try {
            if (!isActiveUser(userId, tenantId)
                    || !businessGuard.hasPermission(userId, PERMISSION_INBOX_CREATE)) {
                throw new ServiceException(401, "令牌无效或已停用");
            }
            String externalMsgId = ChannelInboxInboundSupport.tokenMsgId(
                    tokenId, msgId, text, LocalDateTime.now());
            Map<String, Object> result;
            try {
                result = inboxService.submitAsUserClaiming(
                        new ChannelInboxService.SubmitRequest(text, null, "token", externalMsgId), userId);
            } catch (ServiceException parseFailed) {
                if ("INBOX_PARSE_RETRY".equals(parseFailed.getMessage())) {
                    throw new ServiceException(503, "消息暂时无法解析，请稍后重试");
                }
                throw parseFailed;
            }
            boolean duplicate = Boolean.TRUE.equals(result.get("duplicate"));
            Long inboxId = number(result.get("id"));
            if (!duplicate && inboxId != null) {
                jdbcTemplate.update("UPDATE channel_inbox_item SET inbound_token_id=?, sender_resolve='token'"
                                + " WHERE id=? AND tenant_id=? AND deleted=0",
                        tokenId, inboxId, tenantId);
                jdbcTemplate.update("UPDATE channel_inbox_token SET use_count=use_count+1, last_used_time=NOW()"
                                + " WHERE id=? AND tenant_id=? AND deleted=0",
                        tokenId, tenantId);
            }
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("inboxId", inboxId == null ? "" : inboxId);
            view.put("duplicate", duplicate);
            return view;
        } finally {
            TenantContextHolder.setTenantId(previousTenant);
            TenantContextHolder.setIgnore(previousIgnore);
        }
    }

    /** 令牌级二次限流：按令牌编号计数，防止单令牌被刷。 */
    private void acquireTokenRate(Long tokenId) {
        if (rateLimiterRedisDAO == null) {
            return;
        }
        Boolean allowed = rateLimiterRedisDAO.tryAcquire("inbox-token:" + tokenId,
                TOKEN_RATE_COUNT, TOKEN_RATE_SECONDS, TimeUnit.SECONDS);
        if (!Boolean.TRUE.equals(allowed)) {
            throw new ServiceException(GlobalErrorCodeConstants.TOO_MANY_REQUESTS.getCode(),
                    GlobalErrorCodeConstants.TOO_MANY_REQUESTS.getMsg());
        }
    }

    private boolean isActiveUser(Long userId, Long tenantId) {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM system_users"
                        + " WHERE id=? AND tenant_id=? AND deleted=0 AND status=0",
                Long.class, userId, tenantId);
        return count != null && count > 0;
    }

    /** 仅从 {@code Authorization: Bearer cit_xxx} 取令牌；其它形式一律视为无效。 */
    private static String extractBearerToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (StrUtil.isBlank(header)) {
            return null;
        }
        String value = header.trim();
        if (!value.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }
        String token = value.substring(7).trim();
        return token.startsWith("cit_") && token.length() > 4 ? token : null;
    }

    private static byte[] readBodyBounded(HttpServletRequest request) {
        long declared = request.getContentLengthLong();
        if (declared > MAX_BODY_BYTES) {
            throw new ServiceException(413, "内容过大");
        }
        try (InputStream in = request.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                if (out.size() + read > MAX_BODY_BYTES) {
                    throw new ServiceException(413, "内容过大");
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        } catch (IOException error) {
            throw new ServiceException(400, "内容读取失败");
        }
    }

    private static String extractText(byte[] rawBody) {
        Map<?, ?> payload = parseBody(rawBody);
        Object value = payload.get("text");
        return value == null ? null : StrUtil.trimToNull(String.valueOf(value));
    }

    private static String extractMsgId(byte[] rawBody) {
        Map<?, ?> payload = parseBody(rawBody);
        for (String key : List.of("msgId", "msg_id")) {
            Object value = payload.get(key);
            if (value != null && StrUtil.isNotBlank(String.valueOf(value))) {
                return String.valueOf(value);
            }
        }
        return null;
    }

    private static Map<?, ?> parseBody(byte[] rawBody) {
        if (rawBody == null || rawBody.length == 0) {
            throw new ServiceException(400, "内容不能为空");
        }
        try {
            Map<?, ?> payload = JsonUtils.parseObject(new String(rawBody, StandardCharsets.UTF_8), Map.class);
            return payload == null ? Map.of() : payload;
        } catch (RuntimeException error) {
            throw new ServiceException(400, "内容格式错误");
        }
    }

    private String endpointUrl() {
        String configured = StrUtil.trimToNull(tokenEndpoint);
        return configured != null ? configured : "/admin-api/channel/inbox/token-in";
    }

    private static Long number(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }
}
