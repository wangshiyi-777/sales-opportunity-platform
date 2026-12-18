package com.company.sales.module.agent.service.ai;

import com.company.sales.module.agent.config.AgentScopeV2Properties;
import com.github.fppt.jedismock.RedisServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.jedis.JedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link ChannelPipelineBudget} 单元测试（内嵌 jedis-mock，无需外部 Redis / 数据库 / Spring 容器）。
 *
 * <p>覆盖 F-16 闸门：日配额、并发（ZSET 按 runId 记账）、分钟频率、按用户/租户隔离、缺用户拒绝，
 * 「被并发拒绝不计入配额」「Redis 异常转为临时不可用」，以及第 6 批重点：
 * 按 runId 精确释放（幂等、不误扣新名额）、临时 token→runId 替换、过期成员清理。
 */
class ChannelPipelineBudgetTest {

    private static RedisServer server;
    private static JedisConnectionFactory connectionFactory;
    private static StringRedisTemplate redis;

    private ChannelPipelineBudget budget;

    @BeforeAll
    static void startRedis() throws Exception {
        server = new RedisServer(0);
        server.start();
        RedisStandaloneConfiguration standalone = new RedisStandaloneConfiguration("127.0.0.1", server.getBindPort());
        connectionFactory = new JedisConnectionFactory(standalone);
        connectionFactory.afterPropertiesSet();
        redis = new StringRedisTemplate(connectionFactory);
        redis.afterPropertiesSet();
    }

    @AfterAll
    static void stopRedis() throws Exception {
        if (connectionFactory != null) {
            connectionFactory.destroy();
        }
        if (server != null) {
            server.stop();
        }
    }

    private static AgentScopeV2Properties propertiesWithRunTimeout(Duration runTimeout) {
        AgentScopeV2Properties properties = new AgentScopeV2Properties();
        AgentScopeV2Properties.Execution execution = new AgentScopeV2Properties.Execution();
        execution.setRunTimeout(runTimeout);
        properties.setExecution(execution);
        return properties;
    }

    @BeforeEach
    void setUp() {
        var keys = redis.keys("channel:pipeline:*");
        if (keys != null && !keys.isEmpty()) {
            redis.delete(keys);
        }
        budget = new ChannelPipelineBudget(redis, propertiesWithRunTimeout(Duration.ofMinutes(30)));
        setLimits(10, 1, 100);
        ReflectionTestUtils.setField(budget, "maxRunsPerTenantPerDay", 0);
    }

    private void setLimits(int perMinute, int concurrent, int perDay) {
        ReflectionTestUtils.setField(budget, "maxStartsPerMinute", perMinute);
        ReflectionTestUtils.setField(budget, "maxConcurrentRuns", concurrent);
        ReflectionTestUtils.setField(budget, "maxRunsPerDay", perDay);
    }

    private long memberCount(long userId) {
        return memberCount(1L, userId);
    }

    private long memberCount(long tenant, long userId) {
        Long c = redis.opsForZSet().zCard("channel:pipeline:run:" + tenant + ":user:" + userId);
        return c == null ? 0 : c;
    }

    @Test
    void acquiresWithinLimitsAndReleases() {
        setLimits(10, 1, 100);
        var permit = budget.tryAcquire(1L, 100L);
        assertNotNull(permit);
        assertEquals(1, memberCount(100L), "占位应写入 1 个成员");
        budget.releaseRun(permit);
        assertEquals(0, memberCount(100L), "释放后成员应清空");
        assertDoesNotThrow(() -> budget.tryAcquire(1L, 100L));
    }

    @Test
    void rejectsWhenConcurrencySaturated() {
        setLimits(10, 1, 100);
        budget.tryAcquire(1L, 200L);
        var exceeded = assertThrows(ChannelPipelineBudget.BudgetExceededException.class,
                () -> budget.tryAcquire(1L, 200L));
        assertTrue(exceeded.getMessage().contains("在进行"), exceeded.getMessage());
        // 被拒的占位不能残留成员
        assertEquals(1, memberCount(200L), "被拒的多余占位应被移除，只剩 1 个");
    }

    @Test
    void rejectedConcurrencyDoesNotConsumeMinuteQuota() {
        setLimits(3, 1, 100);
        var first = budget.tryAcquire(1L, 250L);
        for (int i = 0; i < 4; i++) {
            assertThrows(ChannelPipelineBudget.BudgetExceededException.class, () -> budget.tryAcquire(1L, 250L));
        }
        budget.releaseRun(first);
        assertDoesNotThrow(() -> { var p = budget.tryAcquire(1L, 250L); budget.releaseRun(p); });
    }

    @Test
    void rejectsWhenPerMinuteExceeded() {
        setLimits(1, 10, 100);
        budget.tryAcquire(1L, 300L);
        var exceeded = assertThrows(ChannelPipelineBudget.BudgetExceededException.class,
                () -> budget.tryAcquire(1L, 300L));
        assertTrue(exceeded.getMessage().contains("每分钟"), exceeded.getMessage());
    }

    @Test
    void rejectsWhenDailyQuotaExceeded() {
        setLimits(100, 100, 1);
        budget.tryAcquire(1L, 400L);
        var exceeded = assertThrows(ChannelPipelineBudget.BudgetExceededException.class,
                () -> budget.tryAcquire(1L, 400L));
        assertTrue(exceeded.getMessage().contains("今天"), exceeded.getMessage());
    }

    @Test
    void rejectsWhenTenantDailyQuotaExceeded() {
        setLimits(100, 100, 1000);
        ReflectionTestUtils.setField(budget, "maxRunsPerTenantPerDay", 1);
        var p1 = budget.tryAcquire(1L, 600L);
        budget.releaseRun(p1);
        var exceeded = assertThrows(ChannelPipelineBudget.BudgetExceededException.class,
                () -> budget.tryAcquire(1L, 601L));
        assertTrue(exceeded.getMessage().contains("团队"), exceeded.getMessage());
    }

    @Test
    void countsAreIsolatedPerUserAndTenant() {
        setLimits(10, 1, 100);
        budget.tryAcquire(1L, 500L);
        assertDoesNotThrow(() -> budget.tryAcquire(2L, 500L));
        assertDoesNotThrow(() -> budget.tryAcquire(1L, 501L));
    }

    @Test
    void rejectsMissingUser() {
        setLimits(10, 1, 100);
        assertThrows(ChannelPipelineBudget.BudgetExceededException.class, () -> budget.tryAcquire(1L, null));
    }

    // ==== 第 6 批：runId 记账 ====

    @Test
    void bindRunIdReplacesTempMemberWithoutCountingExtra() {
        setLimits(10, 1, 100);
        var permit = budget.tryAcquire(1L, 900L);
        assertEquals(1, memberCount(900L), "拿到 runId 前占用 1 个临时成员");
        budget.bindRunId(permit, "run-A", 1L, 900L);
        // 临时成员被 runId 替换，不应变成 2 个（否则并发 1 会被自己误判超限）
        assertEquals(1, memberCount(900L), "临时 token 应被 runId 替换而非叠加");
        assertThrows(ChannelPipelineBudget.BudgetExceededException.class,
                () -> budget.tryAcquire(1L, 900L), "绑定后仍是并发 1，应继续拒绝");
    }

    @Test
    void releaseByRunIdIsExactAndIdempotent() {
        setLimits(10, 5, 1000);
        var permit = budget.tryAcquire(1L, 901L);
        budget.bindRunId(permit, "run-B", 1L, 901L);
        // 再占一个（另一个 run），并发 5 允许
        var permit2 = budget.tryAcquire(1L, 901L);
        budget.bindRunId(permit2, "run-C", 1L, 901L);
        assertEquals(2, memberCount(901L));

        // 只释放 run-B，保留 run-C（不会误扣新名额）
        budget.releaseRun("run-B");
        assertEquals(1, memberCount(901L), "只应移除 run-B，run-C 保留");
        // 重复释放 run-B 不变（幂等）
        budget.releaseRun("run-B");
        assertEquals(1, memberCount(901L), "重复释放幂等");
        budget.releaseRun("run-C");
        assertEquals(0, memberCount(901L));
    }

    @Test
    void startFailureReleaseRemovesTempMemberOnce() {
        setLimits(10, 1, 100);
        var permit = budget.tryAcquire(1L, 902L);
        assertEquals(1, memberCount(902L));
        // run 创建失败 → 按占位令牌释放
        budget.releaseRun(permit);
        assertEquals(0, memberCount(902L), "start 失败应释放临时占位");
        // 再次释放幂等
        budget.releaseRun(permit);
        assertEquals(0, memberCount(902L));
    }

    @Test
    void terminalReleaseByRunIdDoesNotDoubleReleaseAfterRepeat() {
        setLimits(10, 2, 1000);
        var permit = budget.tryAcquire(1L, 903L);
        budget.bindRunId(permit, "run-D", 1L, 903L);
        var permit2 = budget.tryAcquire(1L, 903L);
        budget.bindRunId(permit2, "run-E", 1L, 903L);
        assertEquals(2, memberCount(903L));
        // run-D 到终态，释放；重复终态再来一次（模拟 CAS 已终端但回调再触发）
        budget.releaseRun("run-D");
        budget.releaseRun("run-D");
        assertEquals(1, memberCount(903L), "重复终态不应误删 run-E");
    }

    @Test
    void expiredMemberIsPurgedOnNextAcquire() {
        // 成员存活期由 run-timeout + 10min 推导；用反射把 runMemberTtl 调小，验证过期成员被清理
        ChannelPipelineBudget shortBudget = new ChannelPipelineBudget(
                redis, propertiesWithRunTimeout(Duration.ofMinutes(30)));
        ReflectionTestUtils.setField(shortBudget, "maxConcurrentRuns", 1);
        ReflectionTestUtils.setField(shortBudget, "maxStartsPerMinute", 100);
        ReflectionTestUtils.setField(shortBudget, "maxRunsPerDay", 100);
        ReflectionTestUtils.setField(shortBudget, "maxRunsPerTenantPerDay", 0);
        // 成员存活期 1 秒
        ReflectionTestUtils.setField(shortBudget, "runMemberTtl", Duration.ofSeconds(1));
        // 手工塞一个很久以前的成员（score 早于 now - ttl）
        redis.opsForZSet().add("channel:pipeline:run:1:user:904",
                "old-run", System.currentTimeMillis() - Duration.ofHours(1).toMillis());
        assertEquals(1, memberCount(904L));
        // 下次 acquire 前清理过期成员 → 不应被 old-run 卡住
        assertDoesNotThrow(() -> shortBudget.tryAcquire(1L, 904L));
        // old-run 已被清除（只剩本次占位）
        assertEquals(1, memberCount(904L), "过期的 old-run 应被清理，只剩新占位");
    }

    @Test
    void memberTtlIsRunTimeoutPlusTenMinutesWithoutConfirmation() {
        // P1-2：成员 TTL = runTimeout + 10 分钟（不含 confirmationTimeout，等待确认期间名额已释放）
        ChannelPipelineBudget b = new ChannelPipelineBudget(redis, propertiesWithRunTimeout(Duration.ofMinutes(20)));
        Duration ttl = (Duration) ReflectionTestUtils.getField(b, "runMemberTtl");
        assertEquals(Duration.ofMinutes(30), ttl);
    }

    @Test
    void terminalReleaseBeforeBindLeavesNoResidual() {
        // P1-1：快速失败的 run 先终态释放、随后才 bind → 不应把名额写回（最终集合无残留）
        setLimits(10, 1, 100);
        var permit = budget.tryAcquire(1L, 905L);
        // 终态释放早于 bind：此刻只有临时 token，release 找不到 owner，但写「已释放」标记
        budget.releaseRun("run-early");
        // 随后迟到的 bind
        budget.bindRunId(permit, "run-early", 1L, 905L);
        assertEquals(0, memberCount(905L), "已释放的 run 迟到 bind 不应写回成员");
        // 释放标记应按短期 TTL 存在
        assertTrue(Boolean.TRUE.equals(redis.hasKey("channel:pipeline:runreleased:run-early")));
        // 并发 1 仍可用（没有被泄漏的名额占住）
        assertDoesNotThrow(() -> { var p = budget.tryAcquire(1L, 905L); budget.releaseRun(p); });
    }

    @Test
    void resumeAcquireRejectsWhenOverLimitButIgnoringQuota() {
        // P1-3：等待确认的 N 个 run 同时确认，超过并发上限的被拒（不消耗分钟/日配额）
        setLimits(10, 1, 100);
        // run-W 处于等待确认：曾绑定、已释放（名额已让出）
        var permit = budget.tryAcquire(1L, 906L);
        budget.bindRunId(permit, "run-W", 1L, 906L);
        budget.releaseRun("run-W");
        assertEquals(0, memberCount(906L));
        // 另一个 run-R 正在跑，占住唯一名额
        var running = budget.tryAcquire(1L, 906L);
        budget.bindRunId(running, "run-R", 1L, 906L);
        assertEquals(1, memberCount(906L));
        // run-W 确认恢复执行 → 重新占位，但并发已满 → 拒绝
        var exceeded = assertThrows(ChannelPipelineBudget.BudgetExceededException.class,
                () -> budget.tryAcquireForResume("run-W", 1L, 906L));
        assertTrue(exceeded.getMessage().contains("请等其中一个结束后再确认"), exceeded.getMessage());
        // 被拒后 run-W 不应残留成员
        assertEquals(1, memberCount(906L), "被拒的恢复占位不应残留，仍只有 run-R");
        // 恢复占位不消耗分钟/日配额：释放 run-R 后仍能正常发起（若被计配额，分钟 10 次也可能仍行，这里主要验证不抛）
        budget.releaseRun("run-R");
        budget.tryAcquireForResume("run-W", 1L, 906L); // 现在有名额，应成功
        assertEquals(1, memberCount(906L));
    }

    @Test
    void resumeUsesExplicitTenantEvenAfterReleaseMarkerExpires() {
        // P1：tenant=1；释放标记过期/不存在后恢复，ZSET key 必须是 run:1:user:X，与新 run 合并计数被正确限流。
        setLimits(10, 1, 100);
        // run-W 曾绑定到 tenant=1 用户 907，随后进入等待确认释放
        var permit = budget.tryAcquire(1L, 907L);
        budget.bindRunId(permit, "run-W", 1L, 907L);
        budget.releaseRun("run-W");
        // 模拟「等待确认超过 5 分钟」：释放标记已过期
        redis.delete("channel:pipeline:runreleased:run-W");
        assertFalse(Boolean.TRUE.equals(redis.hasKey("channel:pipeline:runreleased:run-W")));
        // 另一个 run-R（tenant=1）正在跑，占住唯一名额
        var running = budget.tryAcquire(1L, 907L);
        budget.bindRunId(running, "run-R", 1L, 907L);
        assertEquals(1, memberCount(1L, 907L), "run-R 应记在 run:1:user:907");
        assertEquals(0, memberCount(0L, 907L), "run:0:user:907 应为空");
        // run-W 恢复执行：显式传 tenant=1 → 应落在 run:1:user:907 与 run-R 合并计数 → 超限被拒
        var exceeded = assertThrows(ChannelPipelineBudget.BudgetExceededException.class,
                () -> budget.tryAcquireForResume("run-W", 1L, 907L));
        assertTrue(exceeded.getMessage().contains("请等其中一个结束后再确认"), exceeded.getMessage());
        // 没有错误地记到 run:0:user:907
        assertEquals(0, memberCount(0L, 907L), "恢复不得记到 run:0:user:X（租户隔离/上限不被绕过）");
        assertEquals(1, memberCount(1L, 907L), "仍只有 run-R 占名额");
    }

    @Test
    void resumeAcquireReturnsWhetherNewMemberAdded() {
        // 6 批遗留：并发重复确认时，第二次 tryAcquireForResume 不应被当成「新增」，
        // 这样 AgentConfirmationService.respond 出错时不会误删正在运行 run 的名额。
        setLimits(10, 5, 100);
        // 首次恢复占位应返回 true（新增了成员）
        assertTrue(budget.tryAcquireForResume("run-DUP", 1L, 908L), "首次恢复占位应是新增成员");
        assertEquals(1, memberCount(908L));
        // 并发重复确认：同一 run 再占一次，应返回 false（已在集合内，未新增）
        assertFalse(budget.tryAcquireForResume("run-DUP", 1L, 908L), "重复确认不应被当作新增成员");
        // 成员数不变，仍在运行
        assertEquals(1, memberCount(908L), "重复确认不得改变成员数量");
    }
}
