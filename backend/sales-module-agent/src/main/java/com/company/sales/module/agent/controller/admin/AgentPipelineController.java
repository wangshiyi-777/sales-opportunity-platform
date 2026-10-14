package com.company.sales.module.agent.controller.admin;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.security.core.util.SecurityFrameworkUtils;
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
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;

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

    @Operation(summary = "启动 Pipeline（SSE 流式）")
    @PostMapping(value = "/run", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public Flux<ServerSentEvent<AiChatStreamRespVO>> run(@RequestBody AiChatReqVO request) {
        long userId = requireUserId();
        return runQueries.authorizeConversationForStart(request.getConversationId(), userId)
                .thenMany(Flux.defer(() -> pipelineRuns.stream(request, userId)))
                .map(this::toSse);
    }

    @Operation(summary = "继续失败或已取消的 Pipeline")
    @PostMapping(value = "/continue", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public Flux<ServerSentEvent<AiChatStreamRespVO>> continueFailed(@RequestParam("conversationId") String conversationId) {
        long userId = requireUserId();
        return pipelineRuns.streamContinuation(conversationId, userId).map(this::toSse);
    }

    @Operation(summary = "重连 Pipeline（断点续传）")
    @GetMapping(value = "/reconnect", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public Flux<ServerSentEvent<AiChatStreamRespVO>> reconnect(
            @RequestParam(value = "runId", required = false) String runId,
            @RequestParam(value = "conversationId", required = false) String conversationId,
            @RequestParam(value = "afterSequence", required = false) Long afterSequence,
            @RequestHeader(name = "Last-Event-ID", required = false) String lastEventId) {
        long userId = requireUserId();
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

    @Operation(summary = "批准或拒绝等待中的工具调用")
    @PostMapping("/confirm")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public Mono<CommonResult<Boolean>> confirm(@RequestBody ToolConfirmationReqVO request) {
        long userId = requireUserId();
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

    private long requireUserId() {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        if (userId == null) {
            throw new IllegalStateException("未登录");
        }
        return userId;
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
}