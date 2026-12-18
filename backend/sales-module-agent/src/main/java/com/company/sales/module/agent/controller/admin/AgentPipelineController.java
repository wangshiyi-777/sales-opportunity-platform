package com.company.sales.module.agent.controller.admin;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.security.core.util.SecurityFrameworkUtils;
import com.company.sales.module.agent.common.BusinessException;
import com.company.sales.module.agent.controller.ai.vo.AiChatReqVO;
import com.company.sales.module.agent.controller.ai.vo.AiChatStreamRespVO;
import com.company.sales.module.agent.controller.ai.vo.PipelineRunStatusRespVO;
import com.company.sales.module.agent.controller.ai.vo.RunningPipelineRunRespVO;
import com.company.sales.module.agent.controller.ai.vo.ToolConfirmationExpiryReqVO;
import com.company.sales.module.agent.controller.ai.vo.ToolConfirmationReqVO;
import com.company.sales.module.agent.service.ai.agentscope.AgentScopePipelineRunService;
import com.company.sales.module.agent.service.ai.run.AgentConfirmationExpiryCoordinator;
import com.company.sales.module.agent.service.ai.run.AgentConfirmationService;
import com.company.sales.module.agent.service.ai.run.AgentRunQueryService;
import com.company.sales.module.agent.service.ai.run.AgentRunReplayService;
import com.company.sales.module.agent.service.ai.run.CancellationCoordinator;
import com.company.sales.module.agent.service.ai.run.PipelineCursorParser;
import com.company.sales.module.agent.service.ai.run.model.RunCursor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import jakarta.servlet.http.HttpServletResponse;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 业务助手 Pipeline（AgentScope 运行层，移植自 manju）。
 *
 * <p>SSE 流式输出 run 事件；写操作走工具审批（confirm）。复用当前登录用户的身份与权限。
 */
@Tag(name = "管理后台 - 业务助手 Pipeline")
@RestController
@RequestMapping("/channel/agent/pipeline")
@RequiredArgsConstructor
public class AgentPipelineController {

    private final AgentScopePipelineRunService pipelineRuns;
    private final AgentRunQueryService runQueries;
    private final AgentRunReplayService replayService;
    private final PipelineCursorParser cursorParser;
    private final CancellationCoordinator cancellations;
    private final AgentConfirmationService confirmations;
    private final AgentConfirmationExpiryCoordinator confirmationExpiry;
    /** F-16：发起 Pipeline 的按用户/租户费用与频率闸门 */
    private final com.company.sales.module.agent.service.ai.ChannelPipelineBudget pipelineBudget;

    @Operation(summary = "启动 Pipeline（SSE 流式）")
    @PostMapping(value = "/run", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public Flux<ServerSentEvent<AiChatStreamRespVO>> run(@RequestBody AiChatReqVO request, HttpServletResponse response) {
        long userId = requireUserId();
        AiChatReqVO safeRequest = channelRequest(request);
        disableProxyBuffering(response);
        Long tenant = tenantId();
        // F-16：并发名额只在「运行真正进入终态」时释放，不能挂在 SSE 传输层的 doFinally——
        // 客户端断开（CANCEL）时 run 仍会在后台跑完，此时释放会绕过并发上限。
        // 终态判定：订阅运行流、看到终态事件（finished=true）才释放；若 SSE 先被取消或流提前结束，
        // 则改用独立订阅 replayThenLive 等到该 run 真正结束后再释放。占位放进 Flux.defer，避免授权失败时泄漏。
        return runQueries.authorizeConversationForStart(safeRequest.getConversationId(), userId)
                .thenMany(Flux.defer(() -> {
                    com.company.sales.module.agent.service.ai.ChannelPipelineBudget.RunPermit permit;
                    try {
                        permit = pipelineBudget.tryAcquire(tenant, userId);
                    } catch (com.company.sales.module.agent.service.ai.ChannelPipelineBudget.BudgetExceededException budgetError) {
                        return Flux.just(toSseErrorEvent(budgetError.getMessage()));
                    }
                    return pipelineRuns.stream(safeRequest, userId, permit)
                            .map(this::toSse);
                }));
    }

    @Operation(summary = "继续失败或已取消的 Pipeline")
    @PostMapping(value = "/continue", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public Flux<ServerSentEvent<AiChatStreamRespVO>> continueFailed(@RequestParam("conversationId") String conversationId,
                                                                    HttpServletResponse response) {
        long userId = requireUserId();
        disableProxyBuffering(response);
        Long tenant = tenantId();
        // F-16：继续同样是一整轮 Agent 运行，必须走同一道闸门；名额同样只在运行终态释放。
        return Flux.defer(() -> {
            com.company.sales.module.agent.service.ai.ChannelPipelineBudget.RunPermit permit;
            try {
                permit = pipelineBudget.tryAcquire(tenant, userId);
            } catch (com.company.sales.module.agent.service.ai.ChannelPipelineBudget.BudgetExceededException budgetError) {
                return Flux.just(toSseErrorEvent(budgetError.getMessage()));
            }
            return pipelineRuns.streamContinuation(conversationId, userId, permit)
                    .map(this::toSse);
        });
    }

    @Operation(summary = "重连 Pipeline（断点续传）")
    @GetMapping(value = "/reconnect", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public Flux<ServerSentEvent<AiChatStreamRespVO>> reconnect(
            @RequestParam(value = "runId", required = false) String runId,
            @RequestParam(value = "conversationId", required = false) String conversationId,
            @RequestParam(value = "afterSequence", required = false) Long afterSequence,
            @RequestHeader(name = "Last-Event-ID", required = false) String lastEventId,
            HttpServletResponse response) {
        long userId = requireUserId();
        disableProxyBuffering(response);
        return runQueries.resolveAuthorizedTarget(runId, conversationId, userId)
                .flatMapMany(run -> {
                    RunCursor cursor = cursorParser.parse(run.getRunId(), afterSequence, lastEventId);
                    return replayService.replayThenLive(cursor.runId(), cursor.afterSequence())
                            .concatMap(event -> runQueries.project(run, event))
                            .map(this::toSse);
                });
    }

    @Operation(summary = "取消 Pipeline")
    @PostMapping("/cancel")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public Mono<CommonResult<Boolean>> cancel(
            @RequestParam(value = "runId", required = false) String runId,
            @RequestParam(value = "conversationId", required = false) String conversationId) {
        long userId = requireUserId();
        return runQueries.resolveAuthorizedTarget(runId, conversationId, userId)
                .flatMap(run -> cancellations.cancel(run.getRunId(), userId))
                .thenReturn(CommonResult.success(true));
    }

    /** 四期（P-12）：业务模块的确认复核钩子（渠道侧注册，用来重新校验权限与可见性） */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private java.util.List<com.company.sales.module.agent.service.ai.confirm.AgentToolConfirmationHook>
            confirmationHooks = java.util.List.of();

    @Operation(summary = "批准或拒绝等待中的工具调用")
    @PostMapping("/confirm")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public Mono<CommonResult<Boolean>> confirm(@RequestBody ToolConfirmationReqVO request) {
        long userId = requireUserId();
        // 四期（P-12）：原来这里直接把决定交给协调器，绕过了业务侧的复核
        // （渠道侧那条 /channel/agent/confirm 会重新跑工具预览、校验权限与可见性）。
        // 现在先过一遍钩子，复核不过直接拒绝，不进入执行。
        if (request.getDecisions() != null) {
            for (var hook : confirmationHooks) {
                var decisions = new com.company.sales.module.agent.service.ai.confirm.AgentToolConfirmationHook.Decisions(
                        request.getDecisions().stream()
                                .filter(java.util.Objects::nonNull)
                                .map(d -> new com.company.sales.module.agent.service.ai.confirm.AgentToolConfirmationHook.Decision(
                                        d.getToolCallId(), Boolean.TRUE.equals(d.getApproved()), java.util.Map.of()))
                                .toList());
                hook.review(request.getRunId(), request.getReplyId(), userId, decisions);
            }
        }
        return confirmations.respond(request, userId).thenReturn(CommonResult.success(true));
    }

    @Operation(summary = "结束已超时的工具审批")
    @PostMapping("/confirm/expire")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public Mono<CommonResult<Boolean>> expireConfirmation(@RequestBody ToolConfirmationExpiryReqVO request) {
        long userId = requireUserId();
        return confirmationExpiry.expireAuthorized(request.getRunId(), request.getReplyId(), userId)
                .map(CommonResult::success);
    }

    @Operation(summary = "查询 Pipeline 运行状态")
    @GetMapping("/status")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public Mono<CommonResult<PipelineRunStatusRespVO>> getStatus(
            @RequestParam(value = "runId", required = false) String runId,
            @RequestParam(value = "conversationId", required = false) String conversationId) {
        long userId = requireUserId();
        return runQueries.status(runId, conversationId, userId).map(CommonResult::success);
    }

    @Operation(summary = "查询运行中的 Pipeline 列表")
    @GetMapping("/running")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public Mono<CommonResult<List<RunningPipelineRunRespVO>>> listRunning() {
        long userId = requireUserId();
        return runQueries.listRunning(userId).map(CommonResult::success);
    }

    /** 渠道平台只开放渠道经营助手：Agent 类型、提示词、审批策略由服务端固定，客户端不能绕过写操作确认 */
    static final String CHANNEL_AGENT_TYPE = "channel_assistant";
    /** 渠道经营助手 · Generative UI 版：工具与普通版一致，只是提示词多一段可视化块约定（由 context.genui 选择） */
    static final String CHANNEL_GENUI_AGENT_TYPE = "channel_assistant_genui";
    private static final int MAX_MESSAGE_LENGTH = 4000;

    static AiChatReqVO channelRequest(AiChatReqVO request) {
        if (request == null || request.getMessage() == null || request.getMessage().isBlank()) {
            throw new BusinessException(400, "消息不能为空");
        }
        String message = request.getMessage().trim();
        if (message.length() > MAX_MESSAGE_LENGTH) {
            throw new BusinessException(400, "消息过长，请精简到 " + MAX_MESSAGE_LENGTH + " 字以内");
        }
        request.setToolExecutionMode("DEFAULT");
        request.setSystemPrompt(null);
        request.setInstruction(null);
        request.setEnabledMcpTools(null);
        request.setEnabledSkills(null);
        request.setModelId(null);
        request.setEnableParallelTools(false);
        Map<String, Object> context = request.getContext();
        request.setAgentType(Boolean.TRUE.equals(context == null ? null : context.get("genui"))
                ? CHANNEL_GENUI_AGENT_TYPE
                : CHANNEL_AGENT_TYPE);
        StringBuilder prefix = new StringBuilder("[今天是 ").append(LocalDate.now()).append("]");
        Object page = context == null ? null : context.get("pageHint");
        if (page instanceof String hint && !hint.isBlank()) {
            String safeHint = hint.replaceAll("[\\[\\]\\r\\n]", " ").trim();
            prefix.append("[").append(safeHint.length() > 200 ? safeHint.substring(0, 200) : safeHint).append("]");
        }
        if (request.getTitle() == null || request.getTitle().isBlank()) {
            request.setTitle(message.length() > 50 ? message.substring(0, 50) : message);
        }
        request.setMessage(prefix + "\n" + message);
        return request;
    }

    /** SSE 经过 nginx 时关闭代理缓冲，保证事件逐条到达前端 */
    private static void disableProxyBuffering(HttpServletResponse response) {
        if (response != null) {
            response.setHeader("X-Accel-Buffering", "no");
            response.setHeader("Cache-Control", "no-cache");
        }
    }

    private long requireUserId() {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        if (userId == null) {
            throw new IllegalStateException("未登录");
        }
        return userId;
    }

    /** 当前租户（多租户关闭时可能为 null，闸门按 0 处理） */
    private Long tenantId() {
        try {
            return com.company.sales.framework.tenant.core.context.TenantContextHolder.getTenantId();
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private ServerSentEvent<AiChatStreamRespVO> toSse(AiChatStreamRespVO event) {
        ServerSentEvent.Builder<AiChatStreamRespVO> builder = ServerSentEvent.<AiChatStreamRespVO>builder(event)
                .event("pipeline-event");
        if (event.getRunId() == null && event.getSequence() == null) {
            return builder.build();
        }
        if (event.getRunId() == null || event.getRunId().isBlank()
                || event.getSequence() == null || event.getSequence() <= 0) {
            throw new IllegalStateException("Pipeline SSE event has incomplete durable identity");
        }
        builder.id(event.getRunId() + ':' + event.getSequence());
        return builder.build();
    }

    /** F-16：频控/配额超限时以单条 SSE error 事件返回（无 runId/sequence，不触发持久身份校验），前端据 error 提示。 */
    ServerSentEvent<AiChatStreamRespVO> toSseErrorEvent(String message) {
        AiChatStreamRespVO event = new AiChatStreamRespVO();
        event.setOutputType("ERROR");
        event.setError(message);
        event.setFinished(Boolean.TRUE);
        return ServerSentEvent.<AiChatStreamRespVO>builder(event).event("pipeline-event").build();
    }
}