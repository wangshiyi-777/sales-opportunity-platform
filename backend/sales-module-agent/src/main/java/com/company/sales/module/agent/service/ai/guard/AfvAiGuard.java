package com.company.sales.module.agent.service.ai.guard;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.tenant.core.context.TenantContextHolder;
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
 *
 * <p>放在 agent 模块（AI 平台侧）而不是渠道模块：渠道、助手、移动端都要用它，
 * 而依赖方向是 {@code channel → agent}，放在这里两边都能直接用，不用再套一层接口。
 */
@Slf4j
@Service
public class AfvAiGuard {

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

    /** 租户编号：多租户关闭（本地开发）时框架不写上下文，回退 0，与库里的默认值一致 */
    private static Long tenantId() {
        Long tenantId = TenantContextHolder.getTenantId();
        return tenantId != null ? tenantId : 0L;
    }

    // ------------------------------------------------------------------ 熔断

    /**
     * 软失败（超时 / 网络 / 服务端错误）熔断后多久自动放一次试探请求。
     * 旧实现熔断后只能手动恢复：12-12 模型连续 5 次超时后，AI 对话停了 5 天没人知道。
     * 余额不足 / 密钥错误 / 模型不存在这类「必须人处理」的失败仍然不自动恢复。
     */
    static final long HALF_OPEN_AFTER_MS = 10 * 60 * 1000L;

    /** 熔断打开的时间与失败类型：用来判断能否自动半开 */
    private final Map<Long, Long> breakerOpenedAt = new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<Long, FailKind> breakerKind = new java.util.concurrent.ConcurrentHashMap<>();

    /** 半开试探最长等多久：模型请求超时是 5 分钟，超过 6 分钟没结果（被取消等）就允许再试一次 */
    static final long HALF_OPEN_PROBE_TIMEOUT_MS = 6 * 60 * 1000L;
    private final Map<Long, Long> halfOpenAt = new java.util.concurrent.ConcurrentHashMap<>();

    /** 是否处于熔断：熔断时不发请求，直接返回 BLOCKED。满冷却期时本次调用会被当作试探请求放行 */
    public boolean blocked(Long modelId) {
        return blocked(modelId, true);
    }

    /** 只看状态、不占用试探名额（给队列「要不要整轮跳过」这类判断用） */
    public boolean peekBlocked(Long modelId) {
        return blocked(modelId, false);
    }

    private boolean blocked(Long modelId, boolean takeProbe) {
        if (modelId == null) {
            return false;
        }
        String state = breakerState.get(modelId);
        if (state == null) {
            // 内存里没有：从库里恢复（重启后仍生效）
            List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT state, reason, fail_kind, started_time"
                    + " FROM channel_ai_breaker WHERE tenant_id=? AND model_id=?", tenantId(), modelId);
            if (rows.isEmpty() || !"open".equals(rows.get(0).get("state"))) {
                return false;
            }
            Map<String, Object> row = rows.get(0);
            breakerState.put(modelId, "open");
            breakerReason.put(modelId, String.valueOf(row.get("reason")));
            breakerKind.put(modelId, parseKind(row.get("fail_kind")));
            breakerOpenedAt.put(modelId, toMillis(row.get("started_time")));
            state = "open";
        }
        long now = System.currentTimeMillis();
        if ("half_open".equals(state)) {
            Long probeStarted = halfOpenAt.get(modelId);
            if (probeStarted == null || now - probeStarted < HALF_OPEN_PROBE_TIMEOUT_MS) {
                // 试探请求正在路上：其它请求先挡住，等试探结果
                return true;
            }
            // 试探请求没有回音（被取消等）：退回 open，下面重新抢试探名额
            breakerState.replace(modelId, "half_open", "open");
        }
        if (!"open".equals(breakerState.get(modelId))) {
            return false;
        }
        if (!takeProbe) {
            return !probeEligible(modelId, now);
        }
        return !tryHalfOpen(modelId, now);
    }

    private boolean probeEligible(Long modelId, long nowMs) {
        FailKind kind = breakerKind.get(modelId);
        if (kind == null || kind.fatal()) {
            return false;
        }
        Long openedAt = breakerOpenedAt.get(modelId);
        return openedAt != null && nowMs - openedAt >= HALF_OPEN_AFTER_MS;
    }

    /** 软失败熔断满冷却期后，只放行一个试探请求（CAS 保证并发下只有一个） */
    boolean tryHalfOpen(Long modelId, long nowMs) {
        if (!probeEligible(modelId, nowMs)) {
            return false;
        }
        boolean won = breakerState.replace(modelId, "open", "half_open");
        if (won) {
            halfOpenAt.put(modelId, nowMs);
            log.info("[aiGuard][熔断半开试探：model={} 已暂停 {} 分钟]", modelId,
                    (nowMs - breakerOpenedAt.get(modelId)) / 60000);
        }
        return won;
    }

    public String blockReason(Long modelId) {
        return modelId == null ? null : breakerReason.get(modelId);
    }

    /** 按失败类型处理熔断 */
    public void onFailure(Long modelId, FailKind kind, String reason) {
        if (modelId == null || kind == null) {
            return;
        }
        if ("half_open".equals(breakerState.get(modelId))) {
            // 试探失败：重新打开，冷却期从现在算
            open(modelId, kind, "自动试探仍失败：" + StrUtil.maxLength(reason, 200));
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

    /** 调用成功：清零软失败计数；若是半开试探成功，自动关闭熔断 */
    public void onSuccess(Long modelId) {
        onSuccess();
        if (modelId != null && "half_open".equals(breakerState.get(modelId))) {
            log.info("[aiGuard][熔断自动恢复：model={}]", modelId);
            resume(modelId);
        }
    }

    private static FailKind parseKind(Object value) {
        try {
            return value == null ? null : FailKind.valueOf(String.valueOf(value));
        } catch (IllegalArgumentException error) {
            return null;
        }
    }

    private static Long toMillis(Object value) {
        if (value instanceof java.time.LocalDateTime time) {
            return time.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        }
        if (value instanceof java.util.Date date) {
            return date.getTime();
        }
        return null;
    }

    private void open(Long modelId, FailKind kind, String reason) {
        String text = StrUtil.maxLength(reason, 480);
        breakerState.put(modelId, "open");
        breakerReason.put(modelId, text);
        breakerKind.put(modelId, kind);
        breakerOpenedAt.put(modelId, System.currentTimeMillis());
        jdbcTemplate.update("INSERT INTO channel_ai_breaker(model_id, model_name, state, fail_kind, reason,"
                        + " started_time, tenant_id) VALUES(?,?, 'open', ?, ?, NOW(), ?)"
                        + " ON DUPLICATE KEY UPDATE state='open', fail_kind=VALUES(fail_kind), reason=VALUES(reason),"
                        + " started_time=NOW()",
                modelId, modelName(modelId), kind.name(), text, tenantId());
        log.warn("[aiGuard][熔断：model={} kind={} reason={}]", modelId, kind, text);
    }

    /** 模型显示名缓存：读「供应商与模型」页面配的 afv_ai_model（查不到缓存空串，页面显示编号） */
    private final Map<Long, String> modelNameCache = new java.util.concurrent.ConcurrentHashMap<>();

    /** 模型显示名（查不到返回 null） */
    private String modelName(Long modelId) {
        if (modelId == null) {
            return null;
        }
        String cached = modelNameCache.computeIfAbsent(modelId, id -> {
            try {
                List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                        "SELECT name FROM afv_ai_model WHERE id = ?", id);
                return rows.isEmpty() || rows.get(0).get("name") == null
                        ? "" : String.valueOf(rows.get(0).get("name"));
            } catch (RuntimeException error) {
                return "";
            }
        });
        return StrUtil.isBlank(cached) ? null : cached;
    }

    /** 手动恢复 */
    public void resume(Long modelId) {
        breakerState.remove(modelId);
        breakerReason.remove(modelId);
        breakerKind.remove(modelId);
        breakerOpenedAt.remove(modelId);
        halfOpenAt.remove(modelId);
        jdbcTemplate.update("UPDATE channel_ai_breaker SET state='closed' WHERE tenant_id=? AND model_id=?",
                tenantId(), modelId);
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
                    tenantId());
        } catch (RuntimeException error2) {
            // 记流水失败不能影响调用本身
            log.warn("[aiGuard][写调用流水失败：{}]", error2.getMessage());
        }
    }

    /** 调用流水分页（带上模型显示名，页面不显示裸编号） */
    public Map<String, Object> page(String caller, String status, LocalDateTime start, LocalDateTime end,
                                    int pageNo, int pageSize) {
        StringBuilder where = new StringBuilder(" WHERE l.tenant_id=? AND l.create_time >= DATE_SUB(NOW(), INTERVAL 90 DAY)");
        List<Object> args = new java.util.ArrayList<>();
        args.add(tenantId());
        if (StrUtil.isNotBlank(caller)) {
            where.append(" AND l.caller=?");
            args.add(caller);
        }
        if (StrUtil.isNotBlank(status)) {
            where.append(" AND l.status=?");
            args.add(status);
        }
        if (start != null) {
            where.append(" AND l.started_time >= ?");
            args.add(start);
        }
        if (end != null) {
            where.append(" AND l.started_time <= ?");
            args.add(end);
        }
        Long total = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_ai_call_log l" + where,
                Long.class, args.toArray());
        args.add(pageSize);
        args.add((pageNo - 1) * pageSize);
        List<Map<String, Object>> list = jdbcTemplate.queryForList(
                "SELECT l.*, m.name AS model_name FROM channel_ai_call_log l"
                        + " LEFT JOIN afv_ai_model m ON m.id = l.model_id" + where
                        + " ORDER BY l.id DESC LIMIT ? OFFSET ?", args.toArray());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", total == null ? 0 : total);
        result.put("list", list);
        return result;
    }

    /** 顶部汇总：今天调用次数 / 失败次数 / token / 近 7 天日均 token / 处于熔断的模型（全部来自真实调用流水） */
    public Map<String, Object> summary() {
        Long tenant = tenantId();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("todayCalls", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_ai_call_log"
                + " WHERE tenant_id=? AND started_time >= CURDATE()", Long.class, tenant));
        result.put("todayFailed", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_ai_call_log"
                + " WHERE tenant_id=? AND started_time >= CURDATE() AND status<>'succeeded'", Long.class, tenant));
        result.put("todayTokens", jdbcTemplate.queryForObject("SELECT COALESCE(SUM(input_tokens+output_tokens),0)"
                + " FROM channel_ai_call_log WHERE tenant_id=? AND started_time >= CURDATE()", Long.class, tenant));
        result.put("weekAvgTokens", jdbcTemplate.queryForObject("SELECT COALESCE(ROUND(SUM(input_tokens+output_tokens)/7),0)"
                + " FROM channel_ai_call_log WHERE tenant_id=? AND started_time >= CURDATE()-INTERVAL 6 DAY", Long.class, tenant));
        // 模型名：熔断表里可能没记（老数据），回落到模型表的显示名，别把「模型 #1」这种编码露给人看
        result.put("breakers", jdbcTemplate.queryForList("SELECT b.model_id,"
                + " COALESCE(b.model_name, m.name, CONCAT('模型 ', b.model_id)) AS model_name,"
                + " b.state, b.fail_kind, b.reason, b.started_time FROM channel_ai_breaker b"
                + " LEFT JOIN afv_ai_model m ON m.id=b.model_id AND m.deleted=0"
                + " WHERE b.tenant_id=? AND b.state='open' ORDER BY b.started_time DESC", tenant));
        return result;
    }

    /** 清理 90 天前的流水 */
    public int cleanExpired() {
        return jdbcTemplate.update("DELETE FROM channel_ai_call_log WHERE tenant_id=?"
                + " AND create_time < DATE_SUB(NOW(), INTERVAL 90 DAY)", tenantId());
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

    /** 取 HTTP 状态码（沿异常链找；反射兜底能覆盖 WebClient 一类实现） */
    public static Integer httpStatus(Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof org.springframework.web.client.HttpStatusCodeException httpError) {
                return httpError.getStatusCode().value();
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
