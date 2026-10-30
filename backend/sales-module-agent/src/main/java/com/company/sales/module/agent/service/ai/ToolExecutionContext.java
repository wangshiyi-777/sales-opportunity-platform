package com.company.sales.module.agent.service.ai;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 工具执行上下文
 * <p>
 * 封装工具执行时所需的用户身份和权限信息。
 * 通过方法参数显式传递，不依赖 SecurityContext（ThreadLocal），
 * 解决 Reactor 异步线程中上下文丢失的问题，同时兼容未来微服务化场景（可通过 HTTP/RPC 序列化传递）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ToolExecutionContext {

    /**
     * 当前操作用户 ID
     */
    private Long userId;

    /**
     * 所有者类型：1=个人（预留扩展团队/企业）
     */
    private Integer ownerType;

    /**
     * 所有者 ID（个人模式下等于 userId）
     */
    private Long ownerId;

    /**
     * 所属 Agent run 编号（用于写工具的幂等与确认留痕；直接调用时可为空）
     */
    private String runId;

    /**
     * 模型给出的工具调用编号（同一 run 内唯一）
     */
    private String toolCallId;

    /**
     * 业务参数：发起运行时由程序填入的通用键值表（如 {@code channel.repositoryId}）。
     *
     * <p>工具只能从这里取「当前任务指定的对象」，**不认模型自己传的参数**——
     * 这是「工具只能读当前任务那个仓库」这类约束的落点。
     */
    @Builder.Default
    private java.util.Map<String, String> businessParams = java.util.Map.of();
}
