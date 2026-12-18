package com.company.sales.module.agent.service.ai.agentscope;

import cn.hutool.core.util.IdUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.company.sales.module.agent.common.BusinessException;
import com.company.sales.module.agent.config.AgentScopeV2Properties;
import com.company.sales.module.agent.config.ai.AiAgentDefinition;
import com.company.sales.module.agent.controller.ai.vo.AiChatReqVO;
import com.company.sales.module.agent.controller.ai.vo.AiChatStreamRespVO;
import com.company.sales.module.agent.controller.ai.vo.AiMultimodalInputVO;
import com.company.sales.module.agent.controller.ai.vo.AiReferenceVO;
import com.company.sales.module.agent.entity.ai.AiModel;
import com.company.sales.module.agent.entity.ai.AgentRun;
import com.company.sales.module.agent.enums.ai.AgentRunStatus;
import com.company.sales.module.agent.service.ai.AgentConversationService;
import com.company.sales.module.agent.service.ai.AgentMessageService;
import com.company.sales.module.agent.service.ai.AiAgentService;
import com.company.sales.module.agent.service.ai.AiModelMultimodalCapabilities;
import com.company.sales.module.agent.service.ai.ChannelPipelineBudget;
import com.company.sales.module.agent.service.ai.agentscope.context.ProjectContext;
import com.company.sales.module.agent.service.ai.agentscope.kernel.AgentKernelSpec;
import com.company.sales.module.agent.service.ai.agentscope.kernel.AgentKernelSpecFactory;
import com.company.sales.module.agent.service.ai.agentscope.kernel.AgentPromptVariables;
import com.company.sales.module.agent.service.ai.agentscope.message.AgentScopeMessageMapper;
import com.company.sales.module.agent.service.ai.agentscope.runtime.AgentRuntimeSchedulers;
import com.company.sales.module.agent.service.ai.agentscope.permission.ToolExecutionMode;
import com.company.sales.module.agent.service.ai.agentscope.skill.AgentScopeSkillRegistry;
import com.company.sales.module.agent.service.ai.agentscope.skill.AgentUserSkillService;
import com.company.sales.module.agent.service.ai.model.AiModelRequestOptions;
import com.company.sales.module.agent.service.ai.run.AgentExecutionRuntimeContextRequests;
import com.company.sales.module.agent.service.ai.run.AgentExecutionFactory;
import com.company.sales.module.agent.service.ai.run.AgentRunCoordinator;
import com.company.sales.module.agent.service.ai.run.AgentRunQueryService;
import com.company.sales.module.agent.service.ai.run.AgentRunReplayService;
import com.company.sales.module.agent.service.ai.run.AgentRuntimeInstanceIdentity;
import com.company.sales.module.agent.service.ai.run.AgentStateSessionIds;
import com.company.sales.module.agent.service.ai.run.RunExecutionSupervisor;
import com.company.sales.module.agent.service.ai.run.kernel.AgentKernelSnapshot;
import com.company.sales.module.agent.service.ai.run.kernel.AgentKernelSnapshotBuilder;
import com.company.sales.module.agent.service.ai.run.kernel.AgentKernelSnapshotPayload;
import com.company.sales.module.agent.service.ai.run.kernel.RunConfigUnavailableException;
import com.company.sales.module.agent.service.ai.run.model.StartAgentExecutionCommand;
import com.company.sales.module.agent.service.ai.run.model.StartAgentRunCommand;
import com.company.sales.module.agent.service.ai.run.model.StartedAgentRun;
import io.agentscope.core.message.Msg;
import io.agentscope.core.skill.AgentSkill;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/** The only production entry point for starting a root AgentScope Harness run. */
@Slf4j
@Service
public final class AgentScopePipelineRunService {

    private static final int MAX_ACTIVE_SKILLS = 8;
    private static final int MAX_ACTIVE_SKILL_CONTENT_LENGTH = 128 * 1024;

    private static final String DEFAULT_SYSTEM_PROMPT = """
            你是一个专业的 AI 视频创作助手，专注于帮助用户进行剧本编辑和分镜设计。

            你的能力包括：
            1. 剧本润色和改写
            2. 分镜脚本生成和编辑
            3. 角色对话优化
            4. 场景描述增强

            当用户提供引用内容时，请基于这些内容进行分析和处理。
            当需要修改内容时，请调用相应的工具来执行操作。

            请用中文回答，保持专业、简洁的风格。
            """;

    private final AgentModelSelector modelSelector;
    private final AiAgentService agentService;
    private final AgentConversationService conversations;
    private final AgentMessageService persistedMessages;
    private final AgentKernelSpecFactory specFactory;
    private final AgentKernelSnapshotBuilder snapshots;
    private final AgentScopeMessageMapper messages;
    private final AgentRunCoordinator coordinator;
    private final AgentExecutionRuntimeContextRequests runtimeContexts;
    private final AgentExecutionFactory executionFactory;
    private final RunExecutionSupervisor supervisor;
    private final AgentRunQueryService runQueries;
    private final AgentRunReplayService replay;
    private final AgentRuntimeInstanceIdentity instanceIdentity;
    private final AgentScopeV2Properties properties;
    private final AgentRuntimeSchedulers schedulers;
    private final ObjectMapper objectMapper;
    private final AgentScopeSkillRegistry skillRegistry;
    private final AgentUserSkillService userSkillService;
    /** F-16：控制器把并发占位令牌透传进来，由运行终态决定释放时机（客户端断开不再提前释放）。 */
    private final ChannelPipelineBudget channelPipelineBudget;

    public AgentScopePipelineRunService(
            AgentModelSelector modelSelector,
            AiAgentService agentService,
            AgentConversationService conversations,
            AgentMessageService persistedMessages,
            AgentKernelSpecFactory specFactory,
            AgentKernelSnapshotBuilder snapshots,
            AgentScopeMessageMapper messages,
            AgentRunCoordinator coordinator,
            AgentExecutionRuntimeContextRequests runtimeContexts,
            AgentExecutionFactory executionFactory,
            RunExecutionSupervisor supervisor,
            AgentRunQueryService runQueries,
            AgentRunReplayService replay,
            AgentRuntimeInstanceIdentity instanceIdentity,
            AgentScopeV2Properties properties,
            AgentRuntimeSchedulers schedulers,
            ObjectMapper objectMapper,
            AgentScopeSkillRegistry skillRegistry,
            AgentUserSkillService userSkillService,
            ChannelPipelineBudget channelPipelineBudget) {
        this.modelSelector = Objects.requireNonNull(modelSelector, "modelSelector must not be null");
        this.agentService = Objects.requireNonNull(agentService, "agentService must not be null");
        this.conversations = Objects.requireNonNull(conversations, "conversations must not be null");
        this.persistedMessages = Objects.requireNonNull(
                persistedMessages, "persistedMessages must not be null");
        this.specFactory = Objects.requireNonNull(specFactory, "specFactory must not be null");
        this.snapshots = Objects.requireNonNull(snapshots, "snapshots must not be null");
        this.messages = Objects.requireNonNull(messages, "messages must not be null");
        this.coordinator = Objects.requireNonNull(coordinator, "coordinator must not be null");
        this.runtimeContexts = Objects.requireNonNull(
                runtimeContexts, "runtimeContexts must not be null");
        this.executionFactory = Objects.requireNonNull(
                executionFactory, "executionFactory must not be null");
        this.supervisor = Objects.requireNonNull(supervisor, "supervisor must not be null");
        this.runQueries = Objects.requireNonNull(runQueries, "runQueries must not be null");
        this.replay = Objects.requireNonNull(replay, "replay must not be null");
        this.instanceIdentity = Objects.requireNonNull(
                instanceIdentity, "instanceIdentity must not be null");
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
        this.schedulers = Objects.requireNonNull(schedulers, "schedulers must not be null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.skillRegistry = Objects.requireNonNull(skillRegistry, "skillRegistry must not be null");
        this.userSkillService = Objects.requireNonNull(
                userSkillService, "userSkillService must not be null");
        this.channelPipelineBudget = Objects.requireNonNull(
                channelPipelineBudget, "channelPipelineBudget must not be null");
    }

    public Flux<AiChatStreamRespVO> stream(AiChatReqVO request, long userId) {
        return stream(request, userId, null);
    }

    /**
     * 同 {@link #stream(AiChatReqVO, long)}，但把并发占位（permit）与本轮 run 绑定。
     *
     * <p>并发名额由 <b>服务端终态出口</b> 释放（运行完成/失败/取消，或进入等待人工确认），不在本流里释放——
     * 客户端断开并不代表 run 结束，SSE 层释放会绕过并发上限，而独立兜底订阅又无生命周期上限。
     * 本方法只负责两种「run 未真正占住算力」的即时释放：
     * <ol>
     *   <li>run 创建失败（start/requireAuthorizedRun 报错）→ 释放占位；</li>
     *   <li>客户端在 runId 拿到之前取消 → 释放占位。</li>
     * </ol>
     * 拿到 runId 后立即 {@link ChannelPipelineBudget#bindRunId} 绑定，之后交给终态出口释放。
     * permit 为 null 时退化为普通流（不接管释放）。
     */
    public Flux<AiChatStreamRespVO> stream(AiChatReqVO request, long userId, ChannelPipelineBudget.RunPermit permit) {
        if (permit == null) {
            return start(request, userId)
                    .flatMap(run -> runQueries.requireAuthorizedRun(run.runId(), userId))
                    .flatMapMany(run -> replay.replayThenLive(run.getRunId(), 0)
                            .concatMap(event -> runQueries.project(run, event)));
        }
        // binder 在 coordinator.start 返回后、supervisor.start 之前就 bindRunId（见 launch），
        // 保证「快速失败的 run 先终态释放、随后才 bind」不会把名额泄漏到 TTL。
        RunPermitBinder binder = new RunPermitBinder(permit, userId);
        return startAndStream(userId, binder, start(request, userId, binder));
    }

    public Flux<AiChatStreamRespVO> streamContinuation(
            String conversationId, long userId) {
        return streamContinuation(conversationId, userId, null);
    }

    /** 同 {@link #streamContinuation(String, long)}，但把并发占位与本轮 run 绑定，语义与 {@link #stream(AiChatReqVO, long, RunPermit)} 一致。 */
    public Flux<AiChatStreamRespVO> streamContinuation(
            String conversationId, long userId, ChannelPipelineBudget.RunPermit permit) {
        if (permit == null) {
            return startContinuation(conversationId, userId)
                    .flatMap(run -> runQueries.requireAuthorizedRun(run.runId(), userId))
                    .flatMapMany(run -> replay.replayThenLive(run.getRunId(), 0)
                            .concatMap(event -> runQueries.project(run, event)));
        }
        RunPermitBinder binder = new RunPermitBinder(permit, userId);
        return startAndStream(userId, binder, startContinuation(conversationId, userId, binder));
    }

    /**
     * 启动并产出事件流。负责「run 未占住算力前的即时释放」：start 失败或 runId 拿到前取消 → 释放占位；
     * 拿到 runId 后 {@link ChannelPipelineBudget#bindRunId} 绑定，后续释放交给服务端终态出口。
     */
    // 包级可见：便于单测直接验证「start 失败/创建前取消/拿到 runId 后」的占位释放语义
    Flux<AiChatStreamRespVO> startAndStream(
            long userId,
            RunPermitBinder binder,
            Mono<StartedAgentRun> started) {
        return started
                .doOnError(error -> {
                    // run 创建失败（coordinator.start 之前报错）：runId 未拿到，释放占位（幂等）
                    binder.releaseIfUnbound();
                })
                .doOnCancel(() -> {
                    // 客户端在 runId 拿到之前就断开：run 还没真正启动，释放临时占位
                    binder.releaseIfUnbound();
                })
                .flatMap(run -> runQueries.requireAuthorizedRun(run.runId(), userId))
                .flatMapMany(run -> replay.replayThenLive(run.getRunId(), 0)
                        .concatMap(event -> runQueries.project(run, event)));
    }

    /**
     * 把并发占位与 runId 绑定的持有器：在 {@link #launch} 里 coordinator.start 返回后立即 bind，
     * 使「快速失败的 run（先终态释放、随后才 bind）」不会把名额泄漏到 TTL；也用 {@code bound} 标记
     * 让 start 失败/创建前取消时只释放一次临时占位。
     */
    final class RunPermitBinder {
        private final ChannelPipelineBudget.RunPermit permit;
        private final long userId;
        private final AtomicBoolean bound = new AtomicBoolean(false);

        RunPermitBinder(ChannelPipelineBudget.RunPermit permit, long userId) {
            this.permit = permit;
            this.userId = userId;
        }

        /** coordinator.start 成功返回、supervisor.start 之前调用：绑定 runId，之后由终态出口释放。 */
        void bind(String runId) {
            bound.set(true);
            channelPipelineBudget.bindRunId(permit, runId, permit.tenantId(), userId);
        }

        /** start 失败或创建前取消：「还没绑定到真实 run」时释放临时占位（幂等）。 */
        void releaseIfUnbound() {
            if (bound.compareAndSet(false, true)) {
                channelPipelineBudget.releaseRun(permit);
            }
        }

        boolean isBound() {
            return bound.get();
        }

        long userId() {
            return userId;
        }
    }

    public Mono<StartedAgentRun> start(AiChatReqVO request, long userId) {
        return start(request, userId, null);
    }

    Mono<StartedAgentRun> start(AiChatReqVO request, long userId, RunPermitBinder binder) {
        if (userId <= 0) {
            return Mono.error(new IllegalArgumentException("userId must be positive"));
        }
        AiChatReqVO safeRequest = Objects.requireNonNull(request, "request must not be null");
        return Mono.fromCallable(() -> prepare(safeRequest, userId))
                .subscribeOn(schedulers.journal())
                .flatMap(prepared -> launch(prepared, binder));
    }

    public Mono<StartedAgentRun> startContinuation(
            String conversationId, long userId) {
        return startContinuation(conversationId, userId, null);
    }

    Mono<StartedAgentRun> startContinuation(
            String conversationId, long userId, RunPermitBinder binder) {
        if (userId <= 0) {
            return Mono.error(new IllegalArgumentException("userId must be positive"));
        }
        String safeConversationId = normalize(conversationId);
        if (safeConversationId == null) {
            return Mono.error(new IllegalArgumentException(
                    "conversationId must not be blank"));
        }

        return runQueries.resolveAuthorizedTarget(null, safeConversationId, userId)
                .flatMap(previous -> {
                    requireContinuableRoot(previous, userId);
                    AgentKernelSnapshot snapshot = persistedSnapshot(previous);
                    String stateSessionId = requireText(
                            previous.getAgentStateSessionId(),
                            "previous.agentStateSessionId");
                    return executionFactory.resolve(snapshot)
                            .onErrorMap(
                                    RunConfigUnavailableException.class,
                                    unavailable -> new BusinessException(
                                            409, "历史 Pipeline 配置已不可用"))
                            .flatMap(spec -> Mono.fromCallable(() ->
                                            prepareContinuation(
                                                    previous,
                                                    spec,
                                                    snapshot,
                                                    userId))
                                    .subscribeOn(schedulers.journal()));
                })
                .flatMap(prepared -> launch(prepared, binder));
    }

    private Mono<StartedAgentRun> launch(PreparedRun prepared, RunPermitBinder binder) {
        return coordinator.start(prepared.admission())
                // 关键：coordinator.start 已把 run 落库（可能随后快速失败进入终态并释放名额），
                // 因此在 supervisor.start（真正开始执行）之前立即把并发占位从临时 token 换成 runId 绑定，
                // 避免「先终态释放、后 bind 写入」把名额泄漏到 TTL。
                .doOnNext(started -> {
                    if (binder != null) {
                        binder.bind(started.runId());
                    }
                })
                .flatMap(started -> runtimeContexts.forRoot(
                                started,
                                prepared.spec().agentDefinitionStableKey(),
                                prepared.project(),
                                prepared.toolExecutionMode())
                                .flatMap(runtime -> supervisor.start(
                                        new StartAgentExecutionCommand(
                                                started,
                                                prepared.executionMessages(),
                                                prepared.snapshot(),
                                                prepared.spec(),
                                                runtime))
                                .thenReturn(started)));
    }

    private PreparedRun prepare(AiChatReqVO request, long userId) {
        String conversationId = normalize(request.getConversationId());
        if (conversationId == null) {
            conversationId = IdUtil.fastSimpleUUID();
            request.setConversationId(conversationId);
        }
        AiAgentDefinition definition = definition(request.getAgentType());
        List<ActiveSkill> activeSkills = resolveActiveSkills(request.getEnabledSkills(), userId);
        request.setEnabledSkills(activeSkills.stream().map(ActiveSkill::name).toList());
        Map<String, String> promptVariables = AgentPromptVariables.fromRequest(request);
        String visibleUserContent = userContent(request, definition, promptVariables);
        String input = input(request, visibleUserContent);
        String systemPrompt = systemPrompt(request, definition, promptVariables, activeSkills);
        AiModel model = AiModelRequestOptions.withReasoningEffort(
                modelSelector.resolve(
                        definition == null ? null : definition.getType(),
                        request.getModelId()),
                request.getReasoningEffort(),
                objectMapper);
        AiModelMultimodalCapabilities.validateInputs(model, request.getMultimodalInputs());
        ToolExecutionMode toolExecutionMode = toolExecutionMode(request);
        request.setToolExecutionMode(toolExecutionMode.name());
        AgentKernelSpec spec = specFactory.createRoot(request, model, systemPrompt, userId);
        AgentKernelSnapshot snapshot = snapshots.build(spec);
        Instant deadline = Instant.now()
                .plus(properties.getExecution().getRunTimeout())
                .truncatedTo(ChronoUnit.MILLIS);
        String title = title(request, definition, visibleUserContent);
        conversations.createOrUpdate(
                conversationId,
                userId,
                request.getProjectId(),
                request.getProjectId() == null ? null : "project",
                request.getProjectId(),
                request.getAgentType(),
                title,
                request.getCategory());

        String runId = IdUtil.fastSimpleUUID();
        StartAgentRunCommand admission = new StartAgentRunCommand(
                runId,
                conversationId,
                userId,
                request.getProjectId(),
                spec.agentDefinitionStableKey(),
                null,
                null,
                null,
                AgentStateSessionIds.conversation(
                        conversationId, spec.agentDefinitionStableKey()),
                snapshot,
                instanceIdentity.value(),
                properties.getExecution().getOwnerLease(),
                deadline,
                visibleUserContent,
                normalize(request.getReferencesJson()));
        ProjectContext project = request.getProjectId() == null
                ? null
                : new ProjectContext(request.getProjectId());
        List<AiMultimodalInputVO> multimodalInputs = request.getMultimodalInputs() == null
                ? List.of()
                : List.copyOf(request.getMultimodalInputs());
        return new PreparedRun(
                spec,
                snapshot,
                admission,
                messages.toUserMessages(input, multimodalInputs),
                project,
                toolExecutionMode);
    }

    private PreparedRun prepareContinuation(
            AgentRun previous,
            AgentKernelSpec spec,
            AgentKernelSnapshot snapshot,
            long userId) {
        if (!Objects.equals(spec.agentDefinitionStableKey(), previous.getAgentType())) {
            throw new BusinessException(409, "历史 Pipeline 的 Agent 配置不一致");
        }
        String input = "继续";
        conversations.createOrUpdate(
                previous.getConversationId(),
                userId,
                previous.getProjectId(),
                previous.getProjectId() == null ? null : "project",
                previous.getProjectId(),
                previous.getAgentType(),
                null,
                null);
        Instant deadline = Instant.now()
                .plus(properties.getExecution().getRunTimeout())
                .truncatedTo(ChronoUnit.MILLIS);
        String runId = IdUtil.fastSimpleUUID();
        StartAgentRunCommand admission = new StartAgentRunCommand(
                runId,
                previous.getConversationId(),
                userId,
                previous.getProjectId(),
                previous.getAgentType(),
                null,
                null,
                null,
                AgentStateSessionIds.recoveryGeneration(
                        previous.getConversationId(), previous.getAgentType(), runId),
                snapshot,
                instanceIdentity.value(),
                properties.getExecution().getOwnerLease(),
                deadline,
                input,
                null);
        ProjectContext project = previous.getProjectId() == null
                ? null
                : new ProjectContext(previous.getProjectId());
        List<Msg> executionMessages = messages.toRecoveredContinuationMessages(
                persistedMessages.listByConversation(previous.getConversationId()),
                input);
        return new PreparedRun(
                spec,
                snapshot,
                admission,
                executionMessages,
                project,
                // 四期安全修复：这里原来写死 FULL_ACCESS —— 它在 AgentToolPermissionPolicy 里
                // 会映射成 PermissionMode.BYPASS，所有写工具都不问就执行。
                // 于是「先让一次运行失败/取消，再调 /pipeline/continue」就能绕过写操作确认，
                // 让模型直接登记到账、改价格、登记还款。
                //
                // 运行表没有保存本轮的 toolExecutionMode，无从还原原策略；
                // 继续运行一律回落到 DEFAULT：只读工具自动放行、写工具必须确认，
                // 与正常对话一致，且不会比原策略更宽松。
                ToolExecutionMode.DEFAULT);
    }

    private void requireContinuableRoot(AgentRun previous, long userId) {
        if (previous.getParentRunId() != null
                || !Objects.equals(previous.getUserId(), userId)) {
            throw new BusinessException(404, "历史 Pipeline 不存在");
        }
        AgentRunStatus status;
        try {
            status = AgentRunStatus.valueOf(previous.getStatus());
        } catch (RuntimeException invalidStatus) {
            throw new BusinessException(409, "历史 Pipeline 状态不可用");
        }
        if (status != AgentRunStatus.FAILED && status != AgentRunStatus.CANCELLED) {
            throw new BusinessException(409, "只有失败或已取消的 Pipeline 可以继续执行");
        }
    }

    private AgentKernelSnapshot persistedSnapshot(AgentRun previous) {
        try {
            String snapshotJson = requireText(
                    previous.getAgentDefinitionSnapshotJson(),
                    "previous.agentDefinitionSnapshotJson");
            String fingerprint = requireText(
                    previous.getKernelFingerprint(),
                    "previous.kernelFingerprint");
            AgentKernelSnapshotPayload payload = objectMapper.readValue(
                    snapshotJson, AgentKernelSnapshotPayload.class);
            return new AgentKernelSnapshot(payload, snapshotJson, fingerprint);
        } catch (JsonProcessingException | IllegalArgumentException invalidSnapshot) {
            throw new BusinessException(409, "历史 Pipeline 配置已不可用");
        }
    }

    private ToolExecutionMode toolExecutionMode(AiChatReqVO request) {
        return ToolExecutionMode.parse(request.getToolExecutionMode());
    }

    private AiAgentDefinition definition(String agentType) {
        String normalized = normalize(agentType);
        return normalized == null ? null : agentService.getRequiredByType(normalized);
    }

    private String systemPrompt(
            AiChatReqVO request,
            AiAgentDefinition definition,
            Map<String, String> promptVariables,
            List<ActiveSkill> activeSkills) {
        String prompt = normalize(request.getSystemPrompt());
        if (prompt == null) {
            prompt = definition == null
                    ? DEFAULT_SYSTEM_PROMPT.strip()
                    : requireText(definition.getSystemPrompt(), "agent.systemPrompt");
        }
        String instruction = normalize(request.getInstruction());
        if (instruction == null && definition != null) {
            instruction = normalize(definition.getInstructionTemplate());
        }
        if (instruction != null) {
            prompt = prompt + "\n\n" + AgentPromptVariables.render(
                    instruction, promptVariables);
        }
        if (!activeSkills.isEmpty()) {
            prompt = prompt + "\n\n" + activeSkillsPrompt(activeSkills);
        }
        return prompt;
    }

    private List<ActiveSkill> resolveActiveSkills(List<String> requestedNames, long userId) {
        if (requestedNames == null || requestedNames.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> names = new LinkedHashSet<>();
        for (String requestedName : requestedNames) {
            String name = normalize(requestedName);
            if (name == null) {
                throw new BusinessException("Skill 名称不能为空");
            }
            names.add(name);
        }
        if (names.size() > MAX_ACTIVE_SKILLS) {
            throw new BusinessException("每次最多主动引用 8 个 Skill");
        }

        Map<String, ActiveSkill> available = new LinkedHashMap<>();
        for (AgentSkill skill : skillRegistry.skills()) {
            available.put(skill.getName(), new ActiveSkill(
                    skill.getName(),
                    skill.getDescription(),
                    skill.getSkillContent(),
                    skill.getSource()));
        }
        for (AgentUserSkillService.UserSkill skill : userSkillService.list(userId)) {
            available.put(skill.name(), new ActiveSkill(
                    skill.name(), skill.description(), skill.content(), skill.source()));
        }

        List<ActiveSkill> activeSkills = names.stream().map(name -> {
            ActiveSkill skill = available.get(name);
            if (skill == null) {
                throw new BusinessException("Skill 不可用: " + name);
            }
            return skill;
        }).toList();
        int contentLength = activeSkills.stream()
                .mapToInt(skill -> skill.content().length())
                .sum();
        if (contentLength > MAX_ACTIVE_SKILL_CONTENT_LENGTH) {
            throw new BusinessException("主动引用的 Skill 正文总长度不能超过 128 KB");
        }
        return activeSkills;
    }

    private String activeSkillsPrompt(List<ActiveSkill> activeSkills) {
        StringBuilder prompt = new StringBuilder("""
                ## 已主动激活的 Skills

                用户为当前请求明确选择了以下 Skill。你必须先理解并遵循这些 Skill 的正文要求，
                不得声称它们不可用；如多个 Skill 之间存在冲突，请指出冲突并请求用户确认。
                """);
        for (ActiveSkill skill : activeSkills) {
            prompt.append("\n### Skill: ").append(skill.name())
                    .append("\n描述：").append(skill.description())
                    .append("\n来源：").append(skill.source())
                    .append("\n\n").append(skill.content()).append('\n');
        }
        return prompt.toString().strip();
    }

    private String userContent(
            AiChatReqVO request,
            AiAgentDefinition definition,
            Map<String, String> promptVariables) {
        String content = normalize(request.getMessage());
        if (content != null) {
            return request.getMessage();
        }
        if (request.getMultimodalInputs() != null && !request.getMultimodalInputs().isEmpty()) {
            return "请分析这些附件。";
        }
        if (definition == null || normalize(definition.getDefaultUserMessage()) == null) {
            throw new BusinessException("Agent 请求缺少用户消息");
        }
        return AgentPromptVariables.render(
                definition.getDefaultUserMessage(), promptVariables);
    }

    private String input(AiChatReqVO request, String userContent) {
        Map<String, Object> context = context(request);
        if (context.isEmpty()) {
            return userContent;
        }
        StringBuilder prompt = new StringBuilder("<references>\n");
        context.forEach((name, value) -> prompt
                .append("<reference name=\"").append(name).append("\">\n")
                .append(value).append("\n</reference>\n\n"));
        return prompt.append("</references>\n\n<user_request>\n")
                .append(userContent)
                .append("\n</user_request>")
                .toString();
    }

    private Map<String, Object> context(AiChatReqVO request) {
        Map<String, Object> context = new LinkedHashMap<>();
        String page = pageContext(request);
        if (page != null) {
            context.put("page_context", page);
        }
        if (request.getContext() != null) {
            context.putAll(request.getContext());
        }
        if (request.getReferences() != null) {
            for (AiReferenceVO reference : request.getReferences()) {
                context.put(referenceKey(reference), referenceContent(reference));
            }
        }
        return context;
    }

    private String pageContext(AiChatReqVO request) {
        if ((request.getAutoReferences() == null || request.getAutoReferences().isEmpty())
                && request.getProjectId() == null) {
            return null;
        }
        StringBuilder value = new StringBuilder("<page_context>\n");
        if (request.getProjectId() != null) {
            value.append("  <project_id>").append(request.getProjectId())
                    .append("</project_id>\n");
        }
        if (request.getAutoReferences() != null) {
            for (AiReferenceVO reference : request.getAutoReferences()) {
                String type = requireText(reference.getType(), "autoReference.type");
                Long id = Objects.requireNonNull(reference.getId(), "autoReference.id must not be null");
                value.append("  <").append(type).append("_id>")
                        .append(id).append("</").append(type).append("_id>\n");
            }
        }
        return value.append("</page_context>").toString();
    }

    private String referenceKey(AiReferenceVO reference) {
        Objects.requireNonNull(reference, "reference must not be null");
        String title = normalize(reference.getTitle());
        return title != null
                ? title
                : requireText(reference.getType(), "reference.type") + '_'
                        + Objects.requireNonNull(reference.getId(), "reference.id must not be null");
    }

    private String referenceContent(AiReferenceVO reference) {
        String metadata = normalize(reference.getMetadata());
        String type = requireText(reference.getType(), "reference.type");
        Long id = Objects.requireNonNull(reference.getId(), "reference.id must not be null");
        if (metadata == null) {
            return "<meta>\n  <type>" + type + "</type>\n  <id>" + id
                    + "</id>\n  <hint>请使用查询工具获取完整内容</hint>\n</meta>";
        }
        try {
            JsonNode node = objectMapper.readTree(metadata);
            if (node == null || !node.isObject()) {
                throw new IllegalArgumentException("reference.metadata must be a JSON object");
            }
            JsonNode fullText = node.get("fullText");
            if (fullText == null || !fullText.isTextual() || fullText.textValue().isBlank()) {
                return "<meta>\n  <type>" + type + "</type>\n  <id>" + id
                        + "</id>\n  <hint>请使用查询工具获取完整内容</hint>\n</meta>";
            }
            return "<meta>\n  <type>" + type + "</type>\n  <id>" + id
                    + "</id>\n</meta>\n<content>\n" + fullText.textValue()
                    + "\n</content>";
        } catch (JsonProcessingException invalidMetadata) {
            throw new IllegalArgumentException("reference.metadata is invalid JSON", invalidMetadata);
        }
    }

    private String title(
            AiChatReqVO request,
            AiAgentDefinition definition,
            String userContent) {
        String title = normalize(request.getTitle());
        if (title == null && normalize(request.getMessage()) != null) {
            title = request.getMessage();
        }
        if (title == null && definition != null) {
            title = definition.getName();
        }
        if (title == null) {
            title = userContent;
        }
        // Titles are generated once from the first visible user prompt. Keep
        // whitespace deterministic so subsequent requests cannot produce a
        // different title merely because of formatting in the prompt.
        title = title.replaceAll("\\s+", " ").trim();
        return title.length() <= 50 ? title : title.substring(0, 50);
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String requireText(String value, String field) {
        String normalized = normalize(value);
        if (normalized == null) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return normalized;
    }

    private record PreparedRun(
            AgentKernelSpec spec,
            AgentKernelSnapshot snapshot,
            StartAgentRunCommand admission,
            List<Msg> executionMessages,
            ProjectContext project,
            ToolExecutionMode toolExecutionMode) {
        private PreparedRun {
            Objects.requireNonNull(spec, "spec must not be null");
            Objects.requireNonNull(snapshot, "snapshot must not be null");
            Objects.requireNonNull(admission, "admission must not be null");
            executionMessages = List.copyOf(executionMessages);
            if (executionMessages.isEmpty()) {
                throw new IllegalArgumentException("executionMessages must not be empty");
            }
            Objects.requireNonNull(toolExecutionMode, "toolExecutionMode must not be null");
        }
    }

    private record ActiveSkill(
            String name,
            String description,
            String content,
            String source) {
        private ActiveSkill {
            name = requireText(name, "activeSkill.name");
            description = requireText(description, "activeSkill.description");
            content = requireText(content, "activeSkill.content");
            source = requireText(source, "activeSkill.source");
        }
    }
}
