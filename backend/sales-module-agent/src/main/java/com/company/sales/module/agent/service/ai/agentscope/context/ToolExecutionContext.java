package com.company.sales.module.agent.service.ai.agentscope.context;

import java.util.Map;

/**
 * AgentScope 运行侧的工具执行上下文。
 *
 * <p>{@code businessParams} 是发起运行时由程序填入的通用业务参数（如 {@code channel.repositoryId}），
 * 一路透传到工具侧；工具只从这里取「当前任务指定的对象」，不认模型传的参数。
 */
public record ToolExecutionContext(
        Long userId,
        Integer ownerType,
        Long ownerId,
        Map<String, String> businessParams) {

    public ToolExecutionContext {
        userId = ContextValues.requirePositive(userId, "userId");
        ownerType = ContextValues.requirePositive(ownerType, "ownerType");
        ownerId = ContextValues.requirePositive(ownerId, "ownerId");
        businessParams = businessParams == null ? Map.of() : Map.copyOf(businessParams);
    }

    public ToolExecutionContext(Long userId, Integer ownerType, Long ownerId) {
        this(userId, ownerType, ownerId, Map.of());
    }
}
