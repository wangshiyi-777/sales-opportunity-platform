package com.company.sales.module.channel.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 渠道模块异步任务线程池（R6-15）。
 *
 * <p>历史遗留：研发空间、导入草稿等多处直接用 {@code Executors.newFixedThreadPool/newSingleThreadExecutor}
 * 自建无界队列线程池，既无 {@code @PreDestroy} 优雅停机，也无拒绝策略，进程停止时可能留下永久
 * {@code status='running'} 的僵尸任务。
 *
 * <p>这里统一收敛为 Spring 托管的 {@link ThreadPoolTaskExecutor}：有界队列 + {@link ThreadPoolExecutor.AbortPolicy}
 * （队列满直接拒绝，由调用方捕获并回「队列已满，请稍后再试」——绝不把长任务回落到请求线程执行，
 * 否则长任务会在 Web 请求线程里改写 {@code TenantContextHolder}，污染该请求后续逻辑）。
 * 容器关闭时 {@code waitForTasksToCompleteOnShutdown} 让在飞任务收尾、到点强制中断。
 */
@Configuration
public class ChannelAsyncExecutorConfig {

    /** 研发目录同步：并发 2，队列有界。 */
    @Bean(name = "channelDevSyncExecutor", destroyMethod = "shutdown")
    public ThreadPoolTaskExecutor channelDevSyncExecutor() {
        return build("dev-catalog-sync", 2, 4, 64);
    }

    /** 仓库手动分析：单线程串行，避免连点把并发打爆。 */
    @Bean(name = "channelDevAnalysisExecutor", destroyMethod = "shutdown")
    public ThreadPoolTaskExecutor channelDevAnalysisExecutor() {
        return build("dev-manual-analysis", 1, 1, 32);
    }

    /** 深度分析（控制器侧排队）：与手动分析分开，单线程串行。 */
    @Bean(name = "channelDevDeepAnalysisExecutor", destroyMethod = "shutdown")
    public ThreadPoolTaskExecutor channelDevDeepAnalysisExecutor() {
        return build("dev-deep-analysis", 1, 1, 32);
    }

    /** 深度智能体 kick：单线程串行。 */
    @Bean(name = "channelDevAgentKickExecutor", destroyMethod = "shutdown")
    public ThreadPoolTaskExecutor channelDevAgentKickExecutor() {
        return build("dev-deep-agent-kick", 1, 1, 32);
    }

    /** 导入草稿解析：并发固定，队列有界。 */
    @Bean(name = "channelImportDraftExecutor", destroyMethod = "shutdown")
    public ThreadPoolTaskExecutor channelImportDraftExecutor() {
        return build("channel-import-draft", 2, 2, 16);
    }

    private ThreadPoolTaskExecutor build(String threadNamePrefix, int core, int max, int queue) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix(threadNamePrefix + "-");
        executor.setCorePoolSize(core);
        executor.setMaxPoolSize(max);
        executor.setQueueCapacity(queue);
        executor.setKeepAliveSeconds(60);
        // 队列满直接拒绝：长任务绝不在请求线程执行（避免污染 TenantContextHolder），由调用方捕获提示
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        // 由容器管理生命周期：ThreadPoolTaskExecutor 实现 InitializingBean，Bean 初始化时自动 initialize()
        return executor;
    }
}
