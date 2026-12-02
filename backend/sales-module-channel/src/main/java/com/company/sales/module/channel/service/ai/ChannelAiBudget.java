package com.company.sales.module.channel.service.ai;

import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 四期（A-1）：大模型调用的并发与费用闸门。
 *
 * <p>原来 `/pipeline/run`、`/mobile/chat`、`/inbox/extract` 都不限流，也没有每日 token 上限，
 * 只有研发侧有额度。这里在「渠道业务发起 AI 调用」的唯一入口
 * （{@link ChannelAgentLlmClient#call}）加两道闸：
 *
 * <ol>
 *   <li><b>并发</b>：同时最多 {@code channel.ai.max-concurrent-calls} 个调用（默认 4）。
 *       超出的直接返回「忙」，避免把 Tomcat 线程和上游额度一起打满。</li>
 *   <li><b>每日 token 上限</b>：按 {@code afv_agent_model_call_usage} 统计当天
 *       （input + output）累计，超过 {@code channel.ai.daily-token-budget}（默认 3000 万）就不再调用。</li>
 * </ol>
 *
 * <p>两道闸都是「拒绝」而不是「排队」：同步调用本来就会占住请求线程，
 * 排队只会让请求更慢、积压更多。
 */
@Slf4j
@Component
public class ChannelAiBudget {

    @Value("${channel.ai.max-concurrent-calls:4}")
    private int maxConcurrentCalls;

    @Value("${channel.ai.daily-token-budget:30000000}")
    private long dailyTokenBudget;

    @Resource
    private JdbcTemplate jdbcTemplate;

    /** 并发闸：初始容量按配置，懒初始化 */
    private volatile Semaphore permits;
    private final AtomicInteger rejectCount = new AtomicInteger();

    private Semaphore permits() {
        if (permits == null) {
            synchronized (this) {
                if (permits == null) {
                    permits = new Semaphore(Math.max(1, maxConcurrentCalls));
                }
            }
        }
        return permits;
    }

    /**
     * 尝试占用一个调用名额。
     *
     * @return 占用成功返回 true；并发已满或今日额度用完返回 false
     */
    public boolean tryAcquire() {
        if (!budgetAvailable()) {
            rejectCount.incrementAndGet();
            log.warn("[channel-ai-budget][今日 token 已用尽（上限 {}），拒绝调用]", dailyTokenBudget);
            return false;
        }
        boolean acquired = permits().tryAcquire();
        if (!acquired) {
            rejectCount.incrementAndGet();
        }
        return acquired;
    }

    /** 释放名额（必须与 {@link #tryAcquire} 成对调用） */
    public void release() {
        permits().release();
    }

    /** 今日已用 token（input + output） */
    public long todayUsedTokens() {
        Long used = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(COALESCE(input_tokens,0)+COALESCE(output_tokens,0)),0)"
                        + " FROM afv_agent_model_call_usage WHERE create_time >= CURDATE()",
                Long.class);
        return used == null ? 0 : used;
    }

    /** 今日额度是否还没用完 */
    public boolean budgetAvailable() {
        if (dailyTokenBudget <= 0) {
            return true;
        }
        try {
            return todayUsedTokens() < dailyTokenBudget;
        } catch (RuntimeException error) {
            // 统计失败不阻断业务（日志留痕）
            log.warn("[channel-ai-budget][统计用量失败，放行：{}]", error.getMessage());
            return true;
        }
    }

    /** 被拒绝的次数（给运维 / 监控看） */
    public int rejectCount() {
        return rejectCount.get();
    }
}
