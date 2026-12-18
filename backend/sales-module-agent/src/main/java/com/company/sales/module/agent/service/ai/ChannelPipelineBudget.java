package com.company.sales.module.agent.service.ai;

import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

/**
 * 业务助手 Pipeline 的「按用户 + 按租户」运行闸门（F-16）。
 *
 * <p>原 {@code /channel/agent/pipeline/run} 与 {@code /continue} 入口没有费用/频率限制，配合
 * {@code run-timeout=30m / max-iters=999} 的松配置，单个用户（或一段脚本）可以反复拉起整轮 Agent，
 * 把模型额度与服务器线程打满。
 *
 * <p>这里在三处收紧：
 * <ol>
 *   <li><b>频率</b>：单用户每分钟最多发起 {@code channel.ai.pipeline.max-starts-per-minute} 次（默认 6 次）；</li>
 *   <li><b>并发</b>：同一用户同时最多 {@code channel.ai.pipeline.max-concurrent-runs} 个运行（默认 2 个）；</li>
 *   <li><b>日配额</b>：单用户每天最多 {@code channel.ai.pipeline.max-runs-per-day} 次（默认 200 次）。</li>
 * </ol>
 *
 * <p><b>并发名额按 runId 记账</b>：每个用户的并发名额用一个 Redis ZSET
 * {@code channel:pipeline:run:{userId}} 存「运行中的 runId」（成员=runId，score=占位时间戳毫秒），
 * 而非共享计数器 INCR/DECR。这样：
 * <ul>
 *   <li>占位先写临时 token，拿到 runId 后 {@link #bindRunId} 用 ZADD/ZREM 替换——不再对共享计数器 DECR，
 *       不会出现「迟到释放误扣新名额」或「decrement 抛异常漏回滚」；</li>
 *   <li>名额由 <b>服务端终态出口</b>（运行完成/失败/取消、进入等待人工确认）按 runId {@link #releaseRun} 精确移除；</li>
 *   <li>过期成员按 {@code now - ttl} 的分数区间在每次 {@link #tryAcquire} 前批量清理（ZREMRANGEBYSCORE），
 *       进程异常退出遗留的名额也会被自然回收；</li>
 *   <li>本产品的并发上限是「按用户」，与租户日配额互不干扰；租户维度只用于日用量汇总。</li>
 * </ul>
 *
 * <p>频率/日配额仍是 INCR + TTL。租户维度通过 key 前缀隔离
 * {@code channel:pipeline:gate:{tenantId}:...}（多租户关闭时 tenantId 为 0）。
 */
@Slf4j
@Service
public class ChannelPipelineBudget {

    /** 触达上限的错误码：与前端约定的「业务受限」提示语义 */
    public static final int BUDGET_EXCEEDED_CODE = 429;

    /** 并发占位成员的兜底存活时长：由 run-timeout 推导（见构造），不另写死数字。 */
    private static final String RUN_MEMBER_OWNER_PREFIX = "channel:pipeline:runowner:";
    private static final String RUN_MEMBER_SET_PREFIX = "channel:pipeline:run:";
    /** 「该 runId 已被释放」的短期标记：防止「先终态释放、后 bind」把名额重新写回泄漏到 TTL。 */
    private static final String RUN_RELEASED_PREFIX = "channel:pipeline:runreleased:";
    /** 释放标记存活时长（足够覆盖「终态释放 → 迟到的 bind」这段竞态窗口，几分钟即可）。 */
    private static final Duration RUN_RELEASED_TTL = Duration.ofMinutes(5);

    @Value("${channel.ai.pipeline.max-starts-per-minute:6}")
    private int maxStartsPerMinute;

    @Value("${channel.ai.pipeline.max-concurrent-runs:2}")
    private int maxConcurrentRuns;

    @Value("${channel.ai.pipeline.max-runs-per-day:200}")
    private int maxRunsPerDay;

    /** 租户级日上限：把同一租户所有用户当日运行次数汇总后封顶，防单租户被一个团队打爆（<=0 不限） */
    @Value("${channel.ai.pipeline.max-runs-per-tenant-per-day:0}")
    private int maxRunsPerTenantPerDay;

    private final StringRedisTemplate redis;
    private final Duration runMemberTtl;

    public ChannelPipelineBudget(StringRedisTemplate redis,
                                 com.company.sales.module.agent.config.AgentScopeV2Properties properties) {
        this.redis = redis;
        // 并发占位成员的存活时长 = run-timeout + 10 分钟缓冲（不含 confirmation-timeout）：
        // 进入等待人工确认时名额会被主动释放，确认后恢复执行会重新占位并重写 score，
        // 所以成员的兜底存活只需覆盖「单次实际运行」的时长即可。进程异常退出后成员也会在这之后
        // 被 ZREMRANGEBYSCORE 清理，不硬编码数字。
        Duration runTimeout = properties != null && properties.getExecution() != null
                && properties.getExecution().getRunTimeout() != null
                ? properties.getExecution().getRunTimeout()
                : Duration.ofMinutes(30);
        this.runMemberTtl = runTimeout.plus(Duration.ofMinutes(10));
    }

    /**
     * 在发起一轮 Pipeline 前调用：先占并发名额（ZSET 临时成员），再计入频率/日配额。
     *
     * <p>顺序很重要：<b>先卡并发</b>，被并发拒绝的请求不计入分钟/日配额（监督意见）。
     *
     * @return 占位成功后返回可传给 {@link #bindRunId}/{@link #releaseRun} 的令牌；超出任一道闸则抛 {@link BudgetExceededException}
     */
    public RunPermit tryAcquire(Long tenantId, Long userId) {
        if (userId == null) {
            throw new BudgetExceededException("缺少登录用户，无法发起 AI 对话");
        }
        long tenant = tenantId == null ? 0L : tenantId;
        String prefix = "channel:pipeline:gate:" + tenant + ":user:" + userId + ":";
        String runSetKey = runSetKey(tenant, userId);
        // 占位成员：先用临时 token，拿到 runId 后 bindRunId 替换（见类注释）
        String tempMember = "pending-" + UUID.randomUUID().toString().replace("-", "");
        // 只有并发占位真正写成功后才需要回滚；不再对共享计数器 DECR
        boolean placed = false;
        try {
            // 1) 并发：cleanup 过期成员 → 占位 → ZCARD 判超限（先占，失败即拒，且不消耗配额）
            if (maxConcurrentRuns > 0) {
                purgeExpiredMembers(tenant, userId);
                long now = System.currentTimeMillis();
                redis.opsForZSet().add(runSetKey, tempMember, now);
                placed = true;
                Long concurrent = redis.opsForZSet().zCard(runSetKey);
                if (concurrent != null && concurrent > maxConcurrentRuns) {
                    redis.opsForZSet().remove(runSetKey, tempMember);
                    placed = false;
                    throw new BudgetExceededException("你已有 " + maxConcurrentRuns + " 个 AI 对话在进行，等一个跑完再发起");
                }
                // 给整个 ZSET 一个兜底过期，避免空集合残留（成员级过期由 score 清理负责）
                redis.expire(runSetKey, runMemberTtl);
            }
            // 2) 频率：分钟级固定窗口
            if (maxStartsPerMinute > 0
                    && incrementWithin("minute", prefix + "minute", Duration.ofMinutes(1)) > maxStartsPerMinute) {
                rollbackTemp(runSetKey, tempMember, placed);
                throw new BudgetExceededException("发起太频繁了，AI 对话每分钟最多 "
                        + maxStartsPerMinute + " 次，请稍后再试");
            }
            // 3) 用户日配额：按自然日重置
            if (maxRunsPerDay > 0) {
                long dailyCap = incrementWithin("day", prefix + "day", Duration.ofDays(2));
                if (dailyCap > maxRunsPerDay) {
                    rollbackTemp(runSetKey, tempMember, placed);
                    throw new BudgetExceededException("今天的 AI 对话次数已用完（每天 " + maxRunsPerDay
                            + " 次），明天再说吧");
                }
            }
            // 4) 租户级日上限：汇总整租户当日次数
            if (maxRunsPerTenantPerDay > 0) {
                String tenantKey = "channel:pipeline:gate:tenant:" + tenant + ":day:" + LocalDate.now(ZoneId.systemDefault());
                long tenantDaily = incrementWithin("raw", tenantKey, Duration.ofDays(2));
                if (tenantDaily > maxRunsPerTenantPerDay) {
                    rollbackTemp(runSetKey, tempMember, placed);
                    throw new BudgetExceededException("这个团队今天的 AI 使用次数已达上限，明天再试");
                }
            }
            return new RunPermit(tenant, userId, tempMember);
        } catch (BudgetExceededException budgetError) {
            throw budgetError;
        } catch (RuntimeException redisError) {
            // Redis 不可用：仅当占位已真正写入时回滚临时成员（ZREM 幂等，不会误扣），再转为可读的临时不可用。
            rollbackTemp(runSetKey, tempMember, placed);
            log.warn("[channel-pipeline-budget][Redis 异常，AI 闸门暂时不可用：{}]", redisError.getMessage());
            throw new BudgetExceededException("AI 助手暂时不可用，请稍后再试");
        }
    }

    /**
     * 运行创建成功后调用：把临时 token 成员替换为真实 runId 成员，并登记 runId→userId 反查，
     * 便于后续按 runId 在服务端终态出口精确释放（无需再传 tenant/user）。
     */
    public void bindRunId(RunPermit permit, String runId, Long tenantId, Long userId) {
        if (permit == null || StrUtil.isBlank(runId) || userId == null) {
            return;
        }
        long tenant = tenantId == null ? 0L : tenantId;
        String runSetKey = runSetKey(tenant, userId);
        try {
            // 若该 runId 已被终态释放（快速失败的 run 先释放、随后才来 bind），则只移除临时 token、
            // 不写入 runId 成员/反查，避免把已释放的名额重新写回、泄漏到 TTL。
            if (Boolean.TRUE.equals(redis.hasKey(RUN_RELEASED_PREFIX + runId))) {
                redis.opsForZSet().remove(runSetKey, permit.member());
                log.debug("[channel-pipeline-budget][runId 已释放，跳过绑定：runId={}]", runId);
                return;
            }
            long now = System.currentTimeMillis();
            redis.opsForZSet().add(runSetKey, runId, now);
            redis.opsForZSet().remove(runSetKey, permit.member());
            // 反查存 tenant:userId，供 releaseRun(runId) 定位所属用户的 ZSET（并发名额按租户+用户隔离）
            redis.opsForValue().set(RUN_MEMBER_OWNER_PREFIX + runId, tenant + ":" + userId, runMemberTtl);
            redis.expire(runSetKey, runMemberTtl);
        } catch (RuntimeException error) {
            log.warn("[channel-pipeline-budget][绑定 runId 失败：runId={}, err={}]", runId, error.getMessage());
        }
    }

    /**
     * 按 runId 释放并发名额：服务端终态出口（完成/失败/取消、进入等待人工确认）统一走这里。
     * 用反查找到所属用户的 ZSET 后 ZREM，幂等（重复调用不会误扣），不依赖共享计数器。
     */
    public void releaseRun(String runId) {
        if (StrUtil.isBlank(runId)) {
            return;
        }
        // 「进入等待人工确认」的回调跑在 Redisson 的 netty 线程上，Redisson 禁止在这类线程里调同步方法
        // （Sync methods can't be invoked from async/rx/reactive listeners）——释放直接失败、名额泄漏：
        // 用户点过几次「新建商机」等写操作后，再发消息就提示「你已有 2 个 AI 对话在进行」。
        // 在非阻塞线程上调用时改到弹性线程池里执行。
        Thread current = Thread.currentThread();
        if (reactor.core.scheduler.Schedulers.isInNonBlockingThread() || current.getName().startsWith("redisson-netty")) {
            reactor.core.scheduler.Schedulers.boundedElastic().schedule(() -> doReleaseRun(runId));
            return;
        }
        doReleaseRun(runId);
    }

    private void doReleaseRun(String runId) {
        try {
            String ownerKey = RUN_MEMBER_OWNER_PREFIX + runId;
            String owner = redis.opsForValue().get(ownerKey);
            if (owner != null) {
                long tenant = tenantOf(owner);
                Long userId = userIdOf(owner);
                if (userId != null) {
                    redis.opsForZSet().remove(runSetKey(tenant, userId), runId);
                }
                redis.delete(ownerKey);
                // 「已释放」标记（值存 tenant:userId）：让迟到的 bindRunId 看到后不再把名额写回。
                redis.opsForValue().set(RUN_RELEASED_PREFIX + runId, owner, RUN_RELEASED_TTL);
            } else {
                // 反查缺失（如终态释放早于 bind）：不要用空值覆盖可能已存在的释放标记（那条标记带 tenant:userId，
                // 是恢复执行定位 ZSET 的重要信息）；仅在「已无标记」时补一个空标记，挡住迟到的 bind。
                if (!Boolean.TRUE.equals(redis.hasKey(RUN_RELEASED_PREFIX + runId))) {
                    redis.opsForValue().set(RUN_RELEASED_PREFIX + runId, "", RUN_RELEASED_TTL);
                }
                log.debug("[channel-pipeline-budget][释放 runId 未找到归属，保留/补释放标记：runId={}]", runId);
            }
        } catch (RuntimeException error) {
            log.warn("[channel-pipeline-budget][按 runId 释放失败：runId={}, err={}]", runId, error.getMessage());
        }
    }

    /**
     * 确认后恢复执行时重新占并发名额：等待人工确认期间名额已释放（不占算力），确认后要重新占一个。
     * 按 runId 重新 ZADD 并 ZCARD 判上限（<b>不消耗分钟/日配额</b>）；超限抛 {@link BudgetExceededException}，
     * 提示「请等其中一个结束后再确认」。
     *
     * <p>tenant 由调用方显式传入（当前请求租户）：释放标记只有 5 分钟 TTL，等待人工确认通常更久，
     * 不能依赖它取 tenant，否则会把恢复的 run 记到 {@code run:0:user:X}，与新 run 的
     * {@code run:{tenant}:user:X} 分开计数，绕过并发上限并破坏租户隔离。
     *
     * <p>仅在本次确实新增成员（ZADD 返回 true）时，超限才回滚该成员——避免并发重复确认把
     * 正在运行的同一个 run 名额误删。
     *
     * @return 本次是否真的新增了成员（true=新占了一个名额；false=该 run 已在集合内，可能是并发重复确认）
     */
    public boolean tryAcquireForResume(String runId, Long tenantId, Long userId) {
        if (StrUtil.isBlank(runId) || userId == null || maxConcurrentRuns <= 0) {
            return false;
        }
        long tenant = tenantId == null ? 0L : tenantId;
        String releasedKey = RUN_RELEASED_PREFIX + runId;
        String runSetKey = runSetKey(tenant, userId);
        try {
            purgeExpiredMembers(tenant, userId);
            long now = System.currentTimeMillis();
            // ZADD 返回是否「新增」成员：同一 run 并发重复确认时第二次返回 false，此时超限不应回滚
            boolean added = Boolean.TRUE.equals(redis.opsForZSet().add(runSetKey, runId, now));
            Long concurrent = redis.opsForZSet().zCard(runSetKey);
            if (concurrent != null && concurrent > maxConcurrentRuns) {
                if (added) {
                    redis.opsForZSet().remove(runSetKey, runId);
                }
                throw new BudgetExceededException("你已有 " + maxConcurrentRuns
                        + " 个 AI 对话在进行，请等其中一个结束后再确认");
            }
            redis.opsForValue().set(RUN_MEMBER_OWNER_PREFIX + runId, tenant + ":" + userId, runMemberTtl);
            redis.expire(runSetKey, runMemberTtl);
            // 已重新占位：清掉释放标记，后续终态可正常再释放
            redis.delete(releasedKey);
            return added;
        } catch (BudgetExceededException exceeded) {
            throw exceeded;
        } catch (RuntimeException error) {
            log.warn("[channel-pipeline-budget][恢复占位失败：runId={}, err={}]", runId, error.getMessage());
            throw new BudgetExceededException("AI 助手暂时不可用，请稍后再试");
        }
    }

    /** 从 owner 串 tenant:userId 取 tenant，缺失/非法回退 0（容错，不抛异常）。 */
    private static long tenantOf(String owner) {
        if (StrUtil.isBlank(owner)) {
            return 0L;
        }
        int sep = owner.indexOf(':');
        if (sep <= 0) {
            return 0L;
        }
        try {
            return Long.parseLong(owner.substring(0, sep));
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    /** 从 owner 串 tenant:userId 取 userId；缺失/非法返回 null。 */
    private static Long userIdOf(String owner) {
        if (StrUtil.isBlank(owner)) {
            return null;
        }
        int sep = owner.indexOf(':');
        if (sep <= 0 || sep >= owner.length() - 1) {
            return null;
        }
        try {
            return Long.parseLong(owner.substring(sep + 1));
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    /** 按占位令牌释放（run 创建前失败 / 创建前取消时用于清掉临时成员；幂等） */
    public void releaseRun(RunPermit permit) {
        if (permit == null) {
            return;
        }
        try {
            long tenant = permit.tenantId() == null ? 0L : permit.tenantId();
            redis.opsForZSet().remove(runSetKey(tenant, permit.userId()), permit.member());
        } catch (RuntimeException error) {
            log.warn("[channel-pipeline-budget][释放占位失败：member={}, err={}]", permit.member(), error.getMessage());
        }
    }

    private void rollbackTemp(String runSetKey, String tempMember, boolean placed) {
        if (!placed) {
            return;
        }
        try {
            redis.opsForZSet().remove(runSetKey, tempMember);
        } catch (RuntimeException error) {
            log.warn("[channel-pipeline-budget][回滚临时占位失败：{}]", error.getMessage());
        }
    }

    /** 清理 score 早于 now-runMemberTtl 的过期成员（进程异常退出遗留的名额按此自然回收）。 */
    private void purgeExpiredMembers(long tenant, Long userId) {
        long cutoff = System.currentTimeMillis() - runMemberTtl.toMillis();
        if (cutoff <= 0) {
            return;
        }
        // 直接按分数区间删除过期成员（原子、幂等），无需先读再删
        redis.opsForZSet().removeRangeByScore(runSetKey(tenant, userId), 0, cutoff);
    }

    private static String runSetKey(long tenant, Long userId) {
        return RUN_MEMBER_SET_PREFIX + tenant + ":user:" + userId;
    }

    /**
     * 首次自增时设置 TTL（day 用当日日期串，天然跨日重置；raw 表示 key 已自带日期）。
     * 若 key 存在却没有过期时间（TTL=-1，如上次 EXPIRE 未生效/进程重启后残留），补设一次 EXPIRE，
     * 避免计数 key 永不过期地累积。
     */
    private long incrementWithin(String unit, String key, Duration ttl) {
        if ("day".equals(unit)) {
            key = key + ":" + LocalDate.now(ZoneId.systemDefault());
        }
        Long value = redis.opsForValue().increment(key);
        long count = value == null ? 0 : value;
        if (count == 1) {
            redis.expire(key, ttl);
        } else {
            // TTL=-1 表示存在但无过期时间：补设，防止计数 key 永久残留
            Long currentTtl = redis.getExpire(key);
            if (currentTtl != null && currentTtl == -1L) {
                redis.expire(key, ttl);
            }
        }
        return count;
    }

    /** 占位令牌：会员（临时 token 或 runId）+ 所属用户，用于精确移除该用户 ZSET 里的成员 */
    public record RunPermit(Long tenantId, Long userId, String member) {
    }

    /** 触达闸门的业务异常，由 AgentExceptionHandler 转成 429 + 可读提示 */
    public static class BudgetExceededException extends RuntimeException {
        public BudgetExceededException(String message) {
            super(message);
        }
    }
}
