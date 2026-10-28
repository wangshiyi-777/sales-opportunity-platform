package com.company.sales.module.channel.service.ai;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * AI 调用守卫：每次调用都写一条流水（不管成败），并按失败类型熔断。
 *
 * <p>致命失败（余额不足 / 密钥失效 / 没配模型）第 1 次就熔断，之后所有调用直接返回 BLOCKED，不发请求。
 */
@Slf4j
@Service
public class ChannelAiGuard {

    /** 失败类型 */
    public enum FailKind {
        NO_MODEL, NO_BALANCE, AUTH, RATE_LIMIT, TIMEOUT, NETWORK, SERVER, EMPTY, PARSE, BLOCKED;

        /** 致命失败：重试也没用，要立刻停 */
        public boolean fatal() {
            return this == NO_MODEL || this == NO_BALANCE || this == AUTH || this == BLOCKED;
        }
    }

    /** 调用方上下文（线程内传递） */
    public record CallContext(String caller, String refType, Long refId, String refName) {
    }

    private static final ThreadLocal<CallContext> CONTEXT = new ThreadLocal<>();

    @Resource
    private JdbcTemplate jdbcTemplate;

    /** 内存熔断状态：modelId -> 状态 */
    private final Map<Long, String> breakerState = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<Long, String> breakerReason = new java.util.concurrent.ConcurrentHashMap<>();
    private final AtomicInteger consecutiveSoftFailures = new AtomicInteger();

    public static void setContext(CallContext context) {
        CONTEXT.set(context);
    }

    public static void clearContext() {
        CONTEXT.remove();
    }

    public static CallContext context() {
        return CONTEXT.get();
    }

    // ------------------------------------------------------------------ 熔断

    /** 是否处于熔断：熔断时不发请求，直接返回 BLOCKED */
    public boolean blocked(Long modelId) {
        if (modelId == null) {
            return false;
        }
        String state = breakerState.get(modelId);
        if (state == null) {
            // 内存里没有：从库里恢复（重启后仍生效）
            List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT state, reason FROM channel_ai_breaker"
                    + " WHERE tenant_id=? AND model_id=?", ChannelTenantContext.tenantId(), modelId);
            if (!rows.isEmpty() && "open".equals(rows.get(0).get("state"))) {
                breakerState.put(modelId, "open");
                breakerReason.put(modelId, String.valueOf(rows.get(0).get("reason")));
                return true;
            }
            return false;
        }
        return "open".equals(state);
    }

    public String blockReason(Long modelId) {
        return modelId == null ? null : breakerReason.get(modelId);
    }

    /** 按失败类型处理熔断 */
    public void onFailure(Long modelId, FailKind kind, String reason) {
        if (modelId == null || kind == null) {
            return;
        }
        if (kind == FailKind.NO_BALANCE || kind == FailKind.AUTH || kind == FailKind.NO_MODEL) {
            open(modelId, kind, reason);
            return;
        }
        if (kind == FailKind.TIMEOUT || kind == FailKind.NETWORK || kind == FailKind.SERVER) {
            // 连续 5 次软失败才暂停
            if (consecutiveSoftFailures.incrementAndGet() >= 5) {
                open(modelId, kind, "连续 5 次失败：" + StrUtil.maxLength(reason, 200));
                consecutiveSoftFailures.set(0);
            }
        }
    }

    public void onSuccess() {
        consecutiveSoftFailures.set(0);
    }

    private void open(Long modelId, FailKind kind, String reason) {
        String text = StrUtil.maxLength(reason, 480);
        breakerState.put(modelId, "open");
        breakerReason.put(modelId, text);
        jdbcTemplate.update("INSERT INTO channel_ai_breaker(model_id, model_name, state, fail_kind, reason,"
                        + " started_time, tenant_id) VALUES(?,?, 'open', ?, ?, NOW(), ?)"
                        + " ON DUPLICATE KEY UPDATE state='open', fail_kind=VALUES(fail_kind), reason=VALUES(reason),"
                        + " started_time=NOW()",
                modelId, null, kind.name(), text, ChannelTenantContext.tenantId());
        log.warn("[aiGuard][熔断：model={} kind={} reason={}]", modelId, kind, text);
    }

    /** 手动恢复 */
    public void resume(Long modelId) {
        breakerState.remove(modelId);
        breakerReason.remove(modelId);
        jdbcTemplate.update("UPDATE channel_ai_breaker SET state='closed' WHERE tenant_id=? AND model_id=?",
                ChannelTenantContext.tenantId(), modelId);
    }

    // ------------------------------------------------------------------ 流水

    public void record(String caller, Long modelId, String status, FailKind kind, Integer httpStatus,
                       String error, Integer attempt, Integer inputTokens, Integer outputTokens,
                       boolean estimated, long durationMs, LocalDateTime started) {
        CallContext context = CONTEXT.get();
        try {
            jdbcTemplate.update("INSERT INTO channel_ai_call_log(caller, ref_type, ref_id, ref_name, model_id,"
                            + " status, fail_kind, http_status, error_message, attempt, input_tokens, output_tokens,"
                            + " tokens_estimated, duration_ms, started_time, tenant_id)"
                            + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    StrUtil.blankToDefault(caller, "unknown"),
                    context == null ? null : context.refType(),
                    context == null ? null : context.refId(),
                    context == null ? null : StrUtil.maxLength(context.refName(), 128),
                    modelId, status, kind == null ? null : kind.name(), httpStatus,
                    StrUtil.maxLength(error, 500), attempt, inputTokens, outputTokens, estimated ? 1 : 0,
                    (int) durationMs, started == null ? LocalDateTime.now() : started,
                    ChannelTenantContext.tenantId());
        } catch (RuntimeException error2) {
            // 记流水失败不能影响调用本身
            log.warn("[aiGuard][写调用流水失败：{}]", error2.getMessage());
        }
    }

    /** 调用流水分页 */
    public Map<String, Object> page(String caller, String status, LocalDateTime start, LocalDateTime end,
                                    int pageNo, int pageSize) {
        StringBuilder where = new StringBuilder(" WHERE tenant_id=? AND create_time >= DATE_SUB(NOW(), INTERVAL 90 DAY)");
        List<Object> args = new java.util.ArrayList<>();
        args.add(ChannelTenantContext.tenantId());
        if (StrUtil.isNotBlank(caller)) {
            where.append(" AND caller=?");
            args.add(caller);
        }
        if (StrUtil.isNotBlank(status)) {
            where.append(" AND status=?");
            args.add(status);
        }
        if (start != null) {
            where.append(" AND started_time >= ?");
            args.add(start);
        }
        if (end != null) {
            where.append(" AND started_time <= ?");
            args.add(end);
        }
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_ai_call_log" + where,
                Long.class, args.toArray());
        args.add(pageSize);
        args.add((pageNo - 1) * pageSize);
        List<Map<String, Object>> list = jdbcTemplate.queryForList("SELECT * FROM channel_ai_call_log" + where
                + " ORDER BY id DESC LIMIT ? OFFSET ?", args.toArray());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", total == null ? 0 : total);
        result.put("list", list);
        return result;
    }

    /** 顶部汇总：今天调用次数 / 失败次数 */
    public Map<String, Object> summary() {
        Long tenant = ChannelTenantContext.tenantId();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("todayCalls", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_ai_call_log"
                + " WHERE tenant_id=? AND started_time >= CURDATE()", Long.class, tenant));
        result.put("todayFailed", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_ai_call_log"
                + " WHERE tenant_id=? AND started_time >= CURDATE() AND status<>'succeeded'", Long.class, tenant));
        result.put("breakers", jdbcTemplate.queryForList("SELECT model_id, model_name, state, fail_kind, reason,"
                + " started_time FROM channel_ai_breaker WHERE tenant_id=? AND state='open'", tenant));
        return result;
    }

    /** 清理 90 天前的流水 */
    public int cleanExpired() {
        return jdbcTemplate.update("DELETE FROM channel_ai_call_log WHERE tenant_id=?"
                + " AND create_time < DATE_SUB(NOW(), INTERVAL 90 DAY)", ChannelTenantContext.tenantId());
    }

    /** 余额（只对 DeepSeek 这类有 /user/balance 的平台查；查不到返回 null，页面显示「—」） */
    public Map<String, Object> queryBalance() {
        try {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT k.url, k.api_key, m.platform, m.name FROM ai_model m"
                            + " JOIN ai_api_key k ON k.id = m.key_id AND k.deleted = b'0'"
                            // 不禁用状态：模型被停用时余额照样要看得到
                            + " WHERE m.deleted = b'0' AND m.type = 1"
                            + " ORDER BY m.status DESC, m.sort, m.id LIMIT 1");
            if (rows.isEmpty()) {
                return null;
            }
            Map<String, Object> row = rows.get(0);
            String platform = String.valueOf(row.get("platform")).toLowerCase();
            String url = String.valueOf(row.get("url"));
            // ai_api_key.api_key 是 MyBatis 加密列（enc: 前缀），要解密后再用
            String apiKey = com.company.sales.framework.mybatis.core.type.PrefixedEncryptTypeHandler
                    .decrypt(String.valueOf(row.get("api_key")));
            if (StrUtil.isBlank(url) || StrUtil.isBlank(apiKey) || !platform.contains("deepseek")) {
                // 其他平台没有统一的余额接口
                return null;
            }
            String base = url.trim();
            if (base.endsWith("/chat/completions")) {
                base = base.substring(0, base.length() - "/chat/completions".length());
            }
            if (base.endsWith("/")) {
                base = base.substring(0, base.length() - 1);
            }
            if (base.endsWith("/v1")) {
                base = base.substring(0, base.length() - 3);
            }
            org.springframework.http.client.SimpleClientHttpRequestFactory factory =
                    new org.springframework.http.client.SimpleClientHttpRequestFactory();
            factory.setConnectTimeout(5000);
            factory.setReadTimeout(8000);
            Map<String, Object> body = org.springframework.web.client.RestClient.builder()
                    .requestFactory(factory)
                    .build()
                    .get()
                    .uri(base + "/user/balance")
                    .header("Authorization", "Bearer " + apiKey)
                    .retrieve()
                    .body(Map.class);
            if (body == null) {
                return null;
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("available", body.get("is_available"));
            List<?> infos = body.get("balance_infos") instanceof List<?> list ? list : List.of();
            if (!infos.isEmpty() && infos.get(0) instanceof Map<?, ?> info) {
                result.put("currency", info.get("currency"));
                result.put("totalBalance", info.get("total_balance"));
            }
            result.put("queriedAt", java.time.LocalDateTime.now().toString().replace('T', ' ').substring(0, 16));
            return result;
        } catch (RuntimeException error) {
            // 查不到就当不支持，页面显示「—」，不报错
            log.warn("[aiGuard][余额查询失败：{}]", error.getMessage());
            return null;
        }
    }

    /** 从异常里识别失败类型与 HTTP 状态码 */
    public static FailKind classify(Throwable error) {
        Integer status = httpStatus(error);
        String message = rootMessage(error);
        if (status != null) {
            if (status == 402) {
                return FailKind.NO_BALANCE;
            }
            if (status == 401 || status == 403) {
                return FailKind.AUTH;
            }
            if (status == 429) {
                return FailKind.RATE_LIMIT;
            }
            if (status >= 500) {
                return FailKind.SERVER;
            }
        }
        String lower = StrUtil.blankToDefault(message, "").toLowerCase();
        if (lower.contains("insufficient") && (lower.contains("balance") || lower.contains("quota"))
                || lower.contains("余额不足") || lower.contains("balance_not_enough")) {
            return FailKind.NO_BALANCE;
        }
        if (lower.contains("invalid api key") || lower.contains("unauthorized") || lower.contains("authentication")
                || lower.contains("密钥")) {
            return FailKind.AUTH;
        }
        if (lower.contains("rate limit") || lower.contains("too many requests")) {
            return FailKind.RATE_LIMIT;
        }
        if (lower.contains("timeout") || lower.contains("timed out") || lower.contains("超时")) {
            return FailKind.TIMEOUT;
        }
        if (lower.contains("connection") || lower.contains("unknownhost") || lower.contains("connect")
                || lower.contains("网络")) {
            return FailKind.NETWORK;
        }
        return FailKind.SERVER;
    }

    /** 取 HTTP 状态码（沿异常链找） */
    public static Integer httpStatus(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof org.springframework.web.reactive.function.client.WebClientResponseException w) {
                return w.getStatusCode().value();
            }
            if (current instanceof org.springframework.web.client.HttpStatusCodeException h) {
                return h.getStatusCode().value();
            }
            try {
                var method = current.getClass().getMethod("getStatusCode");
                Object value = method.invoke(current);
                if (value instanceof org.springframework.http.HttpStatusCode code) {
                    return code.value();
                }
                if (value instanceof Integer code2) {
                    return code2;
                }
            } catch (Exception ignored) {
                // 没有这个方法就继续找
            }
            current = current.getCause() == current ? null : current.getCause();
        }
        return null;
    }

    public static String rootMessage(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return StrUtil.maxLength(StrUtil.blankToDefault(root.getMessage(), root.getClass().getSimpleName()), 500);
    }
}
