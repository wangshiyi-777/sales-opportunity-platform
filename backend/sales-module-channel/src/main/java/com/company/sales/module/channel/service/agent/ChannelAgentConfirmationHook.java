package com.company.sales.module.channel.service.agent;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import com.company.sales.module.agent.service.ai.confirm.AgentToolConfirmationHook;
import com.company.sales.module.agent.service.ai.run.AgentWaitingStatePort;
import com.company.sales.module.agent.service.ai.run.model.PendingConfirmation;
import com.company.sales.module.channel.agent.tool.ChannelWriteTool;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentToolCardVO;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.AI_ACTION_INVALID;

/**
 * 四期（P-12）：把渠道侧的确认复核接到通用确认接口 {@code /channel/agent/pipeline/confirm} 上。
 *
 * <p>通用入口原来跳过业务复核：只要拿得到 runId / replyId 就能直接批准写操作，
 * 不再检查「当前账号是否还能执行这件事」。
 * 这里对每一个「批准」的渠道写工具重新调用 {@code preview()}——
 * 它会按当前权限、可见性、业务前置条件重新算一遍，不通过直接抛异常，确认失败。
 *
 * <p>字段白名单由原确认流程负责；通用接口本身不接受 fields，所以这里只复核「能不能执行」。
 */
@Component
public class ChannelAgentConfirmationHook implements AgentToolConfirmationHook {

    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    @Resource
    private AgentWaitingStatePort waitingState;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Autowired
    private List<ChannelWriteTool> writeTools;

    @Override
    public Decisions review(String runId, String replyId, Long userId, Decisions decisions) {
        if (decisions == null || decisions.items() == null || decisions.items().isEmpty()) {
            return decisions;
        }
        boolean anyApproved = decisions.items().stream().anyMatch(Decision::approved);
        if (!anyApproved) {
            return decisions;
        }
        businessGuard.requirePermission("channel:assistant:query");
        if (StrUtil.isBlank(runId) || StrUtil.isBlank(replyId)) {
            return decisions;
        }
        PendingConfirmation pending = waitingState.getPendingConfirmationAuthorized(runId, userId, replyId)
                .block(TIMEOUT);
        if (pending == null) {
            // 不是渠道这条链路（或已过期），交回下游按原样处理
            return decisions;
        }
        // 复用渠道侧同一份解析：挂起的工具调用 id → 名称 + 入参
        Map<String, ChannelAgentConfirmService.SuspendedCall> calls = new HashMap<>();
        for (var call : ChannelAgentConfirmService.suspendedCalls(pending)) {
            calls.put(call.id(), call);
        }
        List<Decision> reviewed = new ArrayList<>();
        for (Decision decision : decisions.items()) {
            if (decision.approved()) {
                var call = calls.get(decision.toolCallId());
                ChannelWriteTool tool = call == null ? null : tool(call.name());
                if (tool != null) {
                    JSONObject input = new JSONObject();
                    if (call.input() != null) {
                        call.input().forEach(input::set);
                    }
                    // 重新校验：权限 / 可见性 / 业务前置条件，不通过就抛异常，阻止执行
                    AgentToolCardVO card = tool.preview(input);
                    if (card == null) {
                        throw exception(AI_ACTION_INVALID);
                    }
                }
            }
            reviewed.add(decision);
        }
        return new Decisions(reviewed);
    }

    private ChannelWriteTool tool(String name) {
        return writeTools.stream().filter(t -> t.getToolName().equals(name)).findFirst().orElse(null);
    }
}
