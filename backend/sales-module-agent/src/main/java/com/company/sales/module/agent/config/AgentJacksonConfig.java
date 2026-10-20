package com.company.sales.module.agent.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * Agent 模块的 Jackson 2 ObjectMapper。
 *
 * <p>Spring Boot 4 / 渠道商机管理平台 使用 Jackson 3，不再暴露 {@code com.fasterxml.jackson.databind.ObjectMapper}
 * bean，而移植自 manju 的 AgentScope 运行层（事件日志、消息投影等）依赖 Jackson 2 的 ObjectMapper。
 * 这里提供一个独立 bean（命名为 agentObjectMapper，不参与 MVC 序列化）供其注入。
 */
@Configuration
public class AgentJacksonConfig {

    @Bean
    public ObjectMapper agentObjectMapper() {
        return new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    }

    /** 工作空间迁移用的异步执行器（manju AsyncConfig 提供，此处按需补一个）。 */
    @Bean(name = "agentWorkspaceMigrationExecutor")
    public ThreadPoolTaskExecutor agentWorkspaceMigrationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(64);
        executor.setThreadNamePrefix("agent-ws-mig-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }
}