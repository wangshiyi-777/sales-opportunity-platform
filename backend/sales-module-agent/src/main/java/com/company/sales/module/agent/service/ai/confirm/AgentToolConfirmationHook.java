package com.company.sales.module.agent.service.ai.confirm;

/**
 * 业务侧的工具确认复核钩子（四期 P-12）。
 *
 * <p>通用确认接口 {@code /channel/agent/pipeline/confirm} 原来直接把决定交给协调器，
 * 跳过各业务模块自己的复核——比如渠道侧会在批准前重新调一次工具预览，
 * 重新校验权限与可见性，并按「可编辑字段白名单」过滤用户改的字段。
 * 绕过它就等于让确认卡片上的字段可以随意改、且不再校验当前是否还有权限。
 *
 * <p>agent 模块不能反向依赖 channel 模块，所以这里只定义钩子；
 * 业务模块实现成 Bean 后会被 {@code AgentPipelineController} 收集并逐个调用。
 */
public interface AgentToolConfirmationHook {

    /**
     * 处理一批确认决定之前调用。
     *
     * @param runId      运行编号
     * @param replyId    回复编号
     * @param userId     操作人
     * @param decisions  决定（工具调用 + 是否批准 + 用户改过的字段）
     * @return 处理（可能被过滤 / 校验）后的决定；返回 null 表示本钩子不处理，交给下一个
     */
    Decisions review(String runId, String replyId, Long userId, Decisions decisions);

    /** 一次确认请求里的一批决定 */
    record Decisions(java.util.List<Decision> items) {
    }

    /** 单个决定 */
    record Decision(String toolCallId, boolean approved, java.util.Map<String, Object> fields) {
    }
}
