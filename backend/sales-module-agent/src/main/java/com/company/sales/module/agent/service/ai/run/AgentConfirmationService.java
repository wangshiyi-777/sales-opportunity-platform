package com.company.sales.module.agent.service.ai.run;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.company.sales.module.agent.common.BusinessException;
import com.company.sales.module.agent.config.AgentScopeV2Properties;
import com.company.sales.module.agent.controller.ai.vo.ToolConfirmationReqVO;
import com.company.sales.module.agent.service.ai.agentscope.kernel.AgentKernelSpecFactory;
import com.company.sales.module.agent.service.ai.agentscope.permission.ToolExecutionMode;
import com.company.sales.module.agent.service.ai.run.kernel.AgentKernelSnapshot;
import com.company.sales.module.agent.service.ai.run.kernel.AgentKernelSnapshotBuilder;
import com.company.sales.module.agent.service.ai.run.kernel.AgentKernelSnapshotPayload;
import com.company.sales.module.agent.service.ai.run.model.PendingConfirmation;
import com.company.sales.module.agent.service.ai.run.model.ResumeAgentExecutionCommand;
import com.company.sales.module.agent.service.ai.run.model.ResumeConfirmationCommand;
import com.company.sales.module.agent.service.ai.run.model.ResumedAgentRun;
import io.agentscope.core.event.ConfirmResult;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.message.ToolCallState;
import io.agentscope.core.message.UserMessage;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Authorizes, durably claims, and resumes a user-confirmed AgentScope tool pause. */
@Service
public final class AgentConfirmationService {

    private static final TypeReference<Map<String, Object>> OBJECT_MAP = new TypeReference<>() { };

    private final AgentWaitingStatePort waitingState;
    private final AgentExecutionRuntimeContextRequests runtimeContexts;
    private final RunExecutionSupervisor supervisor;
    private final AgentKernelSnapshotBuilder snapshotBuilder;
    private final AgentRuntimeInstanceIdentity instanceIdentity;
    private final AgentScopeV2Properties properties;
    private final ObjectMapper objectMapper;
    /** F-16：等待人工确认期间名额已释放，确认后恢复执行要重新占一个并发名额（超限拒绝）。 */
    private final com.company.sales.module.agent.service.ai.ChannelPipelineBudget pipelineBudget;

    public AgentConfirmationService(
            AgentWaitingStatePort waitingState,
            AgentExecutionRuntimeContextRequests runtimeContexts,
            RunExecutionSupervisor supervisor,
            AgentKernelSnapshotBuilder snapshotBuilder,
            AgentRuntimeInstanceIdentity instanceIdentity,
            AgentScopeV2Properties properties,
            ObjectMapper objectMapper,
            com.company.sales.module.agent.service.ai.ChannelPipelineBudget pipelineBudget) {
        this.waitingState = Objects.requireNonNull(waitingState, "waitingState must not be null");
        this.runtimeContexts = Objects.requireNonNull(
                runtimeContexts, "runtimeContexts must not be null");
        this.supervisor = Objects.requireNonNull(supervisor, "supervisor must not be null");
        this.snapshotBuilder = Objects.requireNonNull(
                snapshotBuilder, "snapshotBuilder must not be null");
        this.instanceIdentity = Objects.requireNonNull(
                instanceIdentity, "instanceIdentity must not be null");
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.pipelineBudget = Objects.requireNonNull(
                pipelineBudget, "pipelineBudget must not be null");
    }

    public Mono<Void> respond(ToolConfirmationReqVO request, long currentUserId) {
        ToolConfirmationReqVO safeRequest = Objects.requireNonNull(
                request, "request must not be null");
        String runId = requireText(safeRequest.getRunId(), "runId");
        String replyId = requireText(safeRequest.getReplyId(), "replyId");
        Map<String, Boolean> decisions = decisions(safeRequest.getDecisions());
        // 必须在请求线程上取租户：后续回调跑在 agent-journal 线程上，TenantContextHolder 读不到。
        Long tenant = currentTenantId();

        return waitingState.getPendingConfirmationAuthorized(
                        runId, currentUserId, replyId)
                .flatMap(pending -> resume(
                        pending, decisions, runId, replyId, currentUserId, tenant));
    }

    private Mono<Void> resume(
            PendingConfirmation pending,
            Map<String, Boolean> decisions,
            String runId,
            String replyId,
            long currentUserId,
            Long tenant) {
        if (!pending.decisionIds().equals(decisions.keySet())) {
            return Mono.error(new BusinessException(
                    409, "确认决定与当前待审批工具不一致"));
        }
        List<ToolUseBlock> toolCalls = suspendedToolCalls(pending);
        Map<String, ToolUseBlock> byId = new LinkedHashMap<>();
        for (ToolUseBlock toolCall : toolCalls) {
            if (toolCall.getId() == null || toolCall.getId().isBlank()
                    || byId.putIfAbsent(toolCall.getId(), toolCall) != null) {
                return Mono.error(new IllegalStateException(
                        "Persisted confirmation contains invalid tool identities"));
            }
        }
        if (!byId.keySet().equals(pending.decisionIds())) {
            return Mono.error(new IllegalStateException(
                    "Persisted confirmation tool calls do not match decision identities"));
        }
        List<ConfirmResult> results = toolCalls.stream()
                .map(toolCall -> new ConfirmResult(
                        decisions.get(toolCall.getId()), toolCall))
                .toList();
        Msg resumeMessage = UserMessage.builder()
                .metadata(Map.of(Msg.METADATA_CONFIRM_RESULTS, results))
                .build();
        ResumeConfirmationCommand transition = new ResumeConfirmationCommand(
                runId,
                currentUserId,
                replyId,
                Set.copyOf(decisions.keySet()),
                decisions,
                instanceIdentity.value(),
                properties.getExecution().getOwnerLease());
        // F-16：等待人工确认期间并发名额已释放，确认后要恢复执行必须重新占一个（超限抛 429 类业务错误，
        // 不消耗分钟/日配额）。租户由当前请求显式传入（不能依赖仅 5 分钟 TTL 的释放标记，否则恢复的 run
        // 会记到 run:0:user:X，与新 run 的 run:{tenant}:user:X 分开计数绕过上限）。占位成功后才落 resume；
        // resume 失败则释放，允许用户重试。tenant 已在 respond() 的请求线程上取得。
        // F-16 遗留修正：只有本次确实新增了并发名额（added=true）才在该 run 出错时释放；
        // 并发重复确认时第二次 tryAcquireForResume 返回 false（run 已在集合内、仍在运行），
        // 若照常 releaseRun 会误删正在运行的 run 的名额。
        return Mono.fromCallable(() -> pipelineBudget.tryAcquireForResume(runId, tenant, currentUserId))
                .flatMap(added -> waitingState.resumeConfirmation(transition)
                        .flatMap(resumed -> launchResume(resumed, resumeMessage))
                        // 若 resumeConfirmation 返回空 Mono（没恢复起来），本次新占的并发名额也无人释放：
                        // 补一个 switchIfEmpty 释放，避免名额泄漏；仅当本次确实新增（added=true）才释放。
                        .switchIfEmpty(Mono.fromRunnable(() -> {
                            if (Boolean.TRUE.equals(added)) {
                                pipelineBudget.releaseRun(runId);
                            }
                        }).then(Mono.empty()))
                        .doOnError(error -> {
                            if (Boolean.TRUE.equals(added)) {
                                pipelineBudget.releaseRun(runId);
                            }
                        }));
    }

    /** 当前请求租户（多租户关闭时为 0，与库默认值一致）。 */
    private static Long currentTenantId() {
        Long tenantId = com.company.sales.framework.tenant.core.context.TenantContextHolder.getTenantId();
        return tenantId != null ? tenantId : 0L;
    }

    private Mono<Void> launchResume(ResumedAgentRun resumed, Msg resumeMessage) {
        AgentKernelSnapshot snapshot = snapshot(resumed);
        ToolExecutionMode toolExecutionMode = ToolExecutionMode.parse(
                snapshot.payload().promptVariables().get(
                        AgentKernelSpecFactory.TOOL_EXECUTION_MODE_VARIABLE));
        return runtimeContexts.forResume(
                        resumed,
                        snapshot.payload().agentDefinitionStableKey(),
                        toolExecutionMode)
                .flatMap(runtime -> supervisor.resume(new ResumeAgentExecutionCommand(
                        resumed, List.of(resumeMessage), snapshot, runtime)));
    }

    private AgentKernelSnapshot snapshot(ResumedAgentRun resumed) {
        try {
            JsonNode root = objectMapper.readTree(resumed.agentDefinitionSnapshotJson());
            AgentKernelSnapshotPayload payload = objectMapper.treeToValue(
                    root, AgentKernelSnapshotPayload.class);
            AgentKernelSnapshot snapshot = snapshotBuilder.build(payload);
            if (!snapshot.fingerprint().equals(resumed.kernelFingerprint())) {
                throw new IllegalStateException(
                        "Persisted resume snapshot fingerprint does not match its payload");
            }
            return snapshot;
        } catch (JsonProcessingException invalidSnapshot) {
            throw new IllegalStateException(
                    "Persisted resume snapshot is invalid", invalidSnapshot);
        }
    }

    private List<ToolUseBlock> suspendedToolCalls(PendingConfirmation pending) {
        try {
            JsonNode parsed = objectMapper.readTree(pending.suspendedToolCallsJson());
            if (!(parsed instanceof ArrayNode array) || array.isEmpty()) {
                throw new IllegalStateException(
                        "Persisted confirmation has no suspended tool calls");
            }
            List<ToolUseBlock> calls = new ArrayList<>();
            for (JsonNode value : array) {
                Map<String, Object> input = objectMap(value.path("input"));
                Map<String, Object> metadata = restoreMetadata(
                        objectMap(value.path("metadata")));
                String state = requireNodeText(value, "state");
                calls.add(new ToolUseBlock(
                        requireNodeText(value, "id"),
                        requireNodeText(value, "name"),
                        input,
                        value.hasNonNull("content") ? value.get("content").asText() : null,
                        metadata,
                        ToolCallState.valueOf(state)));
            }
            return List.copyOf(calls);
        } catch (JsonProcessingException | IllegalArgumentException invalidCalls) {
            throw new IllegalStateException(
                    "Persisted suspended tool calls are invalid", invalidCalls);
        }
    }

    private Map<String, Object> objectMap(JsonNode value) {
        if (!value.isObject()) {
            throw new IllegalArgumentException("Persisted tool call map is invalid");
        }
        return objectMapper.convertValue(value, OBJECT_MAP);
    }

    private Map<String, Object> restoreMetadata(Map<String, Object> metadata) {
        Object signature = metadata.get(ToolUseBlock.METADATA_THOUGHT_SIGNATURE);
        if (!(signature instanceof String encoded)) {
            return metadata;
        }
        Map<String, Object> restored = new LinkedHashMap<>(metadata);
        restored.put(
                ToolUseBlock.METADATA_THOUGHT_SIGNATURE,
                Base64.getDecoder().decode(encoded));
        return Map.copyOf(restored);
    }

    private String requireNodeText(JsonNode value, String field) {
        JsonNode node = value.get(field);
        if (node == null || !node.isTextual() || node.textValue().isBlank()) {
            throw new IllegalArgumentException("Persisted tool call is missing " + field);
        }
        return node.textValue();
    }

    private Map<String, Boolean> decisions(List<ToolConfirmationReqVO.DecisionVO> values) {
        if (values == null || values.isEmpty()) {
            throw new BusinessException(400, "确认决定不能为空");
        }
        Map<String, Boolean> result = new LinkedHashMap<>();
        for (ToolConfirmationReqVO.DecisionVO value : values) {
            if (value == null || value.getApproved() == null) {
                throw new BusinessException(400, "每个工具都必须明确允许或拒绝");
            }
            String toolCallId = requireText(value.getToolCallId(), "toolCallId");
            if (result.putIfAbsent(toolCallId, value.getApproved()) != null) {
                throw new BusinessException(400, "工具确认决定不能重复");
            }
        }
        return Map.copyOf(result);
    }

    private String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(400, field + " 不能为空");
        }
        return value.trim();
    }
}
