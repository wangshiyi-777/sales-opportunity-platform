package com.company.sales.module.channel.service.agent;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.company.sales.module.agent.controller.ai.vo.AiChatReqVO;
import com.company.sales.module.agent.controller.ai.vo.AiMultimodalInputVO;
import com.company.sales.module.agent.entity.ai.AgentEvent;
import com.company.sales.module.agent.entity.ai.AgentRun;
import com.company.sales.module.agent.enums.ai.AgentRunStatus;
import com.company.sales.module.agent.mapper.ai.AgentEventMapper;
import com.company.sales.module.agent.repository.ai.AgentModelCallUsageRepository;
import com.company.sales.module.agent.repository.ai.AgentRunRepository;
import com.company.sales.module.agent.service.ai.AgentConversationService;
import com.company.sales.module.agent.service.ai.agentscope.AgentScopePipelineRunService;
import com.company.sales.module.agent.service.ai.run.model.AgentRunTokenUsage;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.time.Duration;

/**
 * 渠道侧发起 / 跟踪融光运行。
 *
 * <p>后台任务（定时任务 / 排队表）用它发起运行：**用系统账号**、**会话按「任务类型 + 对象」复用**
 * （{@code contextType} + {@code contextId} 写在会话上，工具据此取「当前任务对象」）。
 *
 * <p>发起后**立刻返回 runId**，不在任务线程里阻塞等：深度分析一次要跑很久，
 * 由排队表下一轮查终态、累加用量、决定是否继续。
 */
@Slf4j
@Service
public class ChannelAgentRunService {

    /** 受理后等运行编号出现（协调器在受理时就已落库），最多 ~10 秒 */
    /**
     * 轮询出运行编号的尝试次数 / 间隔。
     *
     * <p>四期调大：原来 40×250ms=10 秒。实测在 17:31 的那次投递里，接口 19.46 秒放弃、
     * 运行 19.55 秒才落库——差 100ms 就判「读不到运行编号」，偶发降级。
     * 放宽到 120×250ms=30 秒，仍远小于模型超时，不会拖住接口。
     */
    private static final int RUN_ID_POLL_ATTEMPTS = 120;
    private static final long RUN_ID_POLL_INTERVAL_MS = 250;
    /** 终态后读助手消息的尝试次数 / 间隔（消息落库可能比 run 终态晚一点点） */
    private static final int FINAL_TEXT_ATTEMPTS = 10;
    private static final long FINAL_TEXT_RETRY_MS = 100;
    /** 取消运行最多等这么久 */
    private static final long CANCEL_TIMEOUT_SECONDS = 5;

    @Resource
    private ChannelAgentSystemAccount systemAccount;
    @Resource
    private AgentScopePipelineRunService pipelineRuns;
    @Resource
    private AgentConversationService conversations;
    @Resource
    private AgentRunRepository runRepository;
    @Resource
    private AgentEventMapper agentEventMapper;
    @Resource
    private AgentModelCallUsageRepository usageRepository;
    @Resource
    private com.company.sales.module.agent.mapper.ai.AgentMessageMapper agentMessageMapper;
    @Resource
    private StructuredResultValidator structuredResultValidator;
    @Resource
    private com.company.sales.module.channel.service.ChannelBusinessGuard businessGuard;
    @Resource
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
    @Resource
    private com.company.sales.module.agent.service.ai.run.CancellationCoordinator cancellations;

    /** 发起一次后台运行，返回 runId；系统账号没配会抛错（调用方先判 {@code isConfigured()}）。 */
    public String start(
            String contextType, Long contextId, String agentType, String title, String message) {
        return start(contextType, contextId, agentType, null, title, message);
    }

    /**
     * 发起一次后台运行，会话可再按 {@code scope} 分桶。
     *
     * <p>{@code scope} 会把同一对象的多次运行**拆成互不相干的多段会话**。深度分析「一个模块一次运行」
     * 就靠它：否则所有模块共用一段会话，历史逐模块累积，越靠后的模块输入越大（试点里第 2 个模块
     * 的**首轮**输入就有 6.6 万 token，全是上一个模块的历史）。
     */
    public String start(
            String contextType, Long contextId, String agentType, String scope, String title, String message) {
        return start(contextType, contextId, agentType, scope, title, message, null);
    }

    /**
     * 发起一次后台运行；{@code systemPrompt} 非空时**覆盖**智能体定义里的系统提示词。
     *
     * <p>渠道那批「单轮调用」功能（助手、导入识别、代码审查……）的提示词是照业务数据现拼的，
     * 不适合挪进定义里，所以在这里传。
     */
    public String start(
            String contextType, Long contextId, String agentType, String scope, String title, String message,
            String systemPrompt) {
        return start(contextType, contextId, agentType, scope, title, message, systemPrompt, null, null);
    }

    /**
     * 发起一次后台运行，并指定模型与多模态输入。
     *
     * <p>{@code modelId} 为空时用默认对话模型；{@code multimodalInputs} 非空时随用户消息一起提交，
     * 由 {@code AgentScopePipelineRunService} 校验「该模型是否支持这些输入类型/传输方式」。
     */
    public String start(
            String contextType, Long contextId, String agentType, String scope, String title, String message,
            String systemPrompt, Long modelId, List<AiMultimodalInputVO> multimodalInputs) {
        long userId = systemAccount.requireSystemUserId();
        String conversationId = conversationId(contextType, contextId, scope);
        // 会话先建好：pipeline 的 prepare() 里还会再 createOrUpdate 一次，
        // 那次于是走「已存在 → UPDATE」这条快路径；不先建则是纯 INSERT，实测慢很多。
        // 上下文用本类自己的事务边界，提交后再发起运行，不会与 prepare 的 FOR UPDATE 互相等待。
        conversations.createOrUpdate(
                conversationId, userId, null, contextType, contextId, agentType,
                StrUtil.blankToDefault(title, agentType), "analysis");
        AiChatReqVO request = new AiChatReqVO();
        request.setConversationId(conversationId);
        request.setAgentType(agentType);
        request.setMessage(message);
        if (StrUtil.isNotBlank(systemPrompt)) {
            request.setSystemPrompt(systemPrompt);
        }
        if (modelId != null) {
            request.setModelId(modelId);
        }
        if (multimodalInputs != null && !multimodalInputs.isEmpty()) {
            request.setMultimodalInputs(List.copyOf(multimodalInputs));
        }
        // 后台任务没有「用户选择工具执行策略」这一步，必须显式给一个：
        // DEFAULT 下只读工具自动放行、写工具才要确认——分析类智能体只给只读工具，正合适
        request.setToolExecutionMode(
                com.company.sales.module.agent.service.ai.agentscope.permission.ToolExecutionMode.DEFAULT.name());

        // 关键：pipelineRuns.start(...) 的 Mono 要**等整轮运行跑完**才完成。
        // 后台任务不能阻塞等，所以订阅它（把执行驱动起来）但不等待，
        // 运行编号从会话里读回来（协调器受理时就已经落库）。
        AgentRun previous = runRepository.findLatestRoot(conversationId);
        String previousRunId = previous == null ? null : previous.getRunId();
        pipelineRuns.start(request, userId)
                .subscribe(
                        started -> { },
                        error -> log.warn("[channel-agent][后台运行结束/失败：conversationId={}, {}]",
                                conversationId, error.getMessage()));
        try {
            return awaitNewRunId(conversationId, previousRunId);
        } catch (IllegalStateException timeout) {
            // 四期：受理落库慢于轮询窗口时，别把整次调用判死。
            // 把会话编号带出去，上层按它再等一次运行终态（运行本身已经受理并在跑）。
            // previousRunId 必须一起带出去：确定性会话会复用同一个会话编号，
            // 上层若按 null 比对，会直接命中上一次已结束的旧运行，把旧回答当成这次的。
            throw new RunAcceptancePending(conversationId, previousRunId, timeout.getMessage());
        }
    }

    /**
     * 运行已受理但编号还没落库。
     *
     * <p>四期新增：模型调用本身只要几秒，慢的是「受理 → 落库」这一步（实测偶发 15 秒左右）。
     * 抛这个异常让 {@code ChannelAgentLlmClient} 按 conversationId 再等一次终态，
     * 而不是把整次投递降级成原文。
     */
    public static class RunAcceptancePending extends IllegalStateException {
        private final String conversationId;
        /** 发起前的运行编号：兜底等待时用它排除旧运行，不能传 null */
        private final String previousRunId;

        public RunAcceptancePending(String conversationId, String previousRunId, String message) {
            super(message);
            this.conversationId = conversationId;
            this.previousRunId = previousRunId;
        }

        public String conversationId() {
            return conversationId;
        }

        public String previousRunId() {
            return previousRunId;
        }
    }

    /** 按会话编号再等一次运行终态（供受理超时的上层兜底，最多等 timeoutSeconds） */
    public Optional<AgentRun> awaitTerminal(String conversationId, String previousRunId, long timeoutSeconds) {
        long deadline = System.currentTimeMillis() + timeoutSeconds * 1000L;
        while (System.currentTimeMillis() < deadline) {
            AgentRun latest = runRepository.findLatestRoot(conversationId);
            if (latest != null && !latest.getRunId().equals(previousRunId)) {
                Optional<AgentRun> terminal = terminal(latest.getRunId());
                if (terminal.isPresent()) {
                    return terminal;
                }
            }
            try {
                Thread.sleep(RUN_ID_POLL_INTERVAL_MS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return Optional.empty();
    }

    /**
     * 发起一次「单轮」运行：**每次一个独立会话**，不带上一次的历史。
     *
     * <p>渠道那批「一次问答」的功能用它。共用会话会让历史逐次累积、越调越贵，所以这里每次都给新会话。
     */
    public String startText(String agentType, String systemPrompt, String message, String title) {
        return start("channel_llm", null, agentType, IdUtil.fastSimpleUUID(), title, message, systemPrompt);
    }

    /**
     * 发起一次「单轮」运行，并指定模型与多模态输入（如发票 / 合同照片）。
     *
     * <p>与 {@link #startText(String, String, String, String)} 一样每次一个独立会话；
     * 区别只是把图片作为多模态输入、并指定支持看图的模型。
     */
    public String startText(String agentType, String systemPrompt, String message, String title,
                            Long modelId, List<AiMultimodalInputVO> multimodalInputs) {
        return start("channel_llm", null, agentType, IdUtil.fastSimpleUUID(), title, message, systemPrompt,
                modelId, multimodalInputs);
    }

    /** 取消一次运行（调用方超时后用它止损，别让运行继续烧额度） */
    public void cancel(String runId) {
        try {
            cancellations.cancel(runId, systemAccount.requireSystemUserId())
                    .block(Duration.ofSeconds(CANCEL_TIMEOUT_SECONDS));
        } catch (RuntimeException error) {
            log.warn("[channel-agent][取消失败：runId={}, {}]", runId, error.getMessage());
        }
    }

    /** 轮询出这次新受理的运行编号 */
    private String awaitNewRunId(String conversationId, String previousRunId) {
        for (int attempt = 0; attempt < RUN_ID_POLL_ATTEMPTS; attempt++) {
            AgentRun latest = runRepository.findLatestRoot(conversationId);
            if (latest != null && !latest.getRunId().equals(previousRunId)) {
                return latest.getRunId();
            }
            try {
                Thread.sleep(RUN_ID_POLL_INTERVAL_MS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        throw new IllegalStateException("后台运行已受理但读不到运行编号：" + conversationId);
    }

    /** 运行终态（没结束返回 empty） */
    public Optional<AgentRun> terminal(String runId) {
        AgentRun run = runRepository.findRun(runId);
        if (run == null) {
            return Optional.empty();
        }
        return AgentRunStatus.valueOf(run.getStatus()).isTerminal()
                ? Optional.of(run)
                : Optional.empty();
    }

    /** 终态事件的载荷 JSON（结构化结果就在里面）；拿不到返回 null */
    public String terminalOutput(String runId) {
        AgentRun run = runRepository.findRun(runId);
        if (run == null || run.getTerminalSequence() == null) {
            return null;
        }
        long sequence = run.getTerminalSequence();
        List<AgentEvent> rows = agentEventMapper.selectReplayRange(runId, sequence - 1, sequence, 1);
        return rows.isEmpty() ? null : rows.get(0).getPayloadJson();
    }

    /** 这次运行累计的 token 用量（含「未知用量」计数） */
    public AgentRunTokenUsage tokens(String runId) {
        return usageRepository.sumTokensByRun(runId);
    }

    /**
     * 读结构化结果并按 schema 校验。
     *
     * <p>不合格时调用方用 {@link StructuredResultValidator#retryMessage} 在同一会话里追问一次
     * （再 {@link #start} 一次即可，会话相同）；还不合格就记失败。
     */
    public StructuredResultValidator.Outcome readStructured(String runId, String schemaJson) {
        return structuredResultValidator.validate(finalAssistantText(runId), schemaJson);
    }

    /** 该运行最后一条助手消息的文本（结构化交卷的内容） */
    public String finalAssistantText(String runId) {
        // 四期修复：run 进入终态与助手消息落库不是同一时刻，实测有过差 0.2 秒的竞态——
        // 客户端判定「运行没有产出内容」并把整次拆解降级。这里终态后再短暂重试几次，
        // 拿到内容就返回，最多多等约 1 秒。
        for (int attempt = 0; attempt < FINAL_TEXT_ATTEMPTS; attempt++) {
            com.company.sales.module.agent.entity.ai.AgentMessage message =
                    agentMessageMapper.selectLastAssistantByRun(runId);
            if (message != null && StrUtil.isNotBlank(message.getContent())) {
                return message.getContent();
            }
            if (attempt < FINAL_TEXT_ATTEMPTS - 1) {
                try {
                    Thread.sleep(FINAL_TEXT_RETRY_MS);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return null;
                }
            }
        }
        return null;
    }

    /** 会话编号：任务类型 + 对象，重复利用。注意**不能含 ':'**（会话编号会成为智能体 state session 的一段） */
    public static String conversationId(String contextType, Long contextId) {
        return conversationId(contextType, contextId, null);
    }

    /** 会话编号 + 可选的段位（{@code scope} 非空时再拼一段，用于「同一对象拆成多段会话」） */
    public static String conversationId(String contextType, Long contextId, String scope) {
        return contextType + '-' + (contextId == null ? "none" : contextId)
                + (StrUtil.isBlank(scope) ? "" : '-' + scope);
    }

    /** 「AI 是怎么分析的」里的一步 */
    public record RunStep(long sequence, String type, String toolName, String payload) {
    }

    /** 一次运行的概览 + 步骤（工具调用）；租户校验由调用方负责 */
    public record RunDetail(String runId, String status, String agentName, String error,
                            List<RunStep> steps) {
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper PAYLOAD_MAPPER =
            new com.fasterxml.jackson.databind.ObjectMapper();

    /** 单步入参 / 结果最多回给前端多少字符（结果常常是整个文件，不能全带） */
    private static final int MAX_ARGS_CHARS = 600;
    private static final int MAX_RESULT_CHARS = 400;

    /** 四期（P-15）：当前账号是否有某个权限（运行记录可见性判断用） */
    public boolean hasPermission(String permission) {
        return businessGuard.hasPermission(permission);
    }

    /**
     * 四期（P-15）：这次运行的发起人。
     *
     * <p>运行表只记了系统账号，真正操作人记在工具执行台账 {@code channel_agent_tool_exec.user_id}。
     * 没有工具调用（纯问答）时返回空集合，只有总控能看到。
     */
    public java.util.Set<Long> actorOf(String runId) {
        return new java.util.HashSet<>(jdbcTemplate.queryForList(
                "SELECT DISTINCT user_id FROM channel_agent_tool_exec WHERE run_id=? AND deleted=0",
                Long.class, runId));
    }

    /**
     * 读运行的步骤：把流式事件**按工具调用归并**成「一次调用 = 一步」。
     *
     * <p>一次工具调用在事件流里是 6 条（CALL_START/DELTA/END + RESULT_START/TEXT_DELTA/END），
     * 入参与结果都是分片流式下发的。这里按 {@code toolCallId} 拼回完整入参，
     * 「读了哪个文件的哪几行」就是从入参里读出来的。单次最多 1000 条事件，超长运行只展示前 1000 条。
     */
    public RunDetail runDetail(String runId) {
        AgentRun run = runRepository.findRun(runId);
        if (run == null) {
            return null;
        }
        Long next = run.getNextSequence();
        List<AgentEvent> rows = next == null || next <= 1
                ? List.of()
                : agentEventMapper.selectReplayRange(runId, 0, next - 1, 1000);

        java.util.LinkedHashMap<String, CallAcc> calls = new java.util.LinkedHashMap<>();
        java.util.ArrayList<RunStep> steps = new java.util.ArrayList<>();
        for (AgentEvent row : rows) {
            String type = row.getRawEventType();
            String callId = row.getToolCallId();
            if (type == null || callId == null) {
                continue;
            }
            if (type.startsWith("TOOL_CALL")) {
                CallAcc acc = calls.computeIfAbsent(callId, key -> new CallAcc());
                if (acc.sequence == 0L) {
                    acc.sequence = row.getSequenceNo() == null ? 0L : row.getSequenceNo();
                }
                String name = toolName(row.getPayloadJson());
                if (name != null && acc.toolName == null) {
                    acc.toolName = name;
                }
                String delta = deltaOf(row.getPayloadJson());
                if (delta != null) {
                    acc.args.append(delta);
                }
            } else if (type.startsWith("TOOL_RESULT")) {
                CallAcc acc = calls.computeIfAbsent(callId, key -> new CallAcc());
                String delta = deltaOf(row.getPayloadJson());
                if (delta != null && acc.result.length() < MAX_RESULT_CHARS) {
                    acc.result.append(delta);
                }
            }
        }
        for (CallAcc acc : calls.values()) {
            steps.add(new RunStep(acc.sequence, "TOOL_CALL", acc.toolName,
                    StrUtil.maxLength(acc.args.toString(), MAX_ARGS_CHARS)));
            if (acc.result.length() > 0) {
                steps.add(new RunStep(acc.sequence + 1, "TOOL_RESULT", acc.toolName,
                        StrUtil.maxLength(acc.result.toString(), MAX_RESULT_CHARS)));
            }
        }
        steps.sort(java.util.Comparator.comparingLong(RunStep::sequence));
        return new RunDetail(
                run.getRunId(), run.getStatus(), run.getAgentName(),
                run.getErrorMessage(), List.copyOf(steps));
    }

    /** 一次工具调用的归并累加器 */
    private static final class CallAcc {
        private long sequence;
        private String toolName;
        private final StringBuilder args = new StringBuilder();
        private final StringBuilder result = new StringBuilder();
    }

    /** 事件载荷里的分片内容（TOOL_CALL_DELTA / TOOL_RESULT_TEXT_DELTA 都是 delta 字段） */
    private static String deltaOf(String payloadJson) {
        if (payloadJson == null || payloadJson.isBlank()) {
            return null;
        }
        try {
            com.fasterxml.jackson.databind.JsonNode node = PAYLOAD_MAPPER.readTree(payloadJson);
            com.fasterxml.jackson.databind.JsonNode delta = node.get("delta");
            return delta != null && delta.isTextual() ? delta.textValue() : null;
        } catch (Exception ignore) {
            return null;
        }
    }

    private static String toolName(String payloadJson) {
        if (payloadJson == null || payloadJson.isBlank()) {
            return null;
        }
        try {
            com.fasterxml.jackson.databind.JsonNode node = PAYLOAD_MAPPER.readTree(payloadJson);
            for (String field : List.of("toolCallName", "toolName", "name")) {
                com.fasterxml.jackson.databind.JsonNode value = node.get(field);
                if (value != null && value.isTextual() && !value.textValue().isBlank()) {
                    return value.textValue();
                }
            }
        } catch (Exception ignore) {
            // 载荷不是 JSON 就不给工具名，不影响展示
        }
        return null;
    }
}
