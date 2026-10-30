package com.company.sales.module.channel.service.ai;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.agent.entity.ai.AgentRun;
import com.company.sales.module.agent.enums.ai.AgentRunStatus;
import com.company.sales.module.agent.service.ai.AiModelService;
import com.company.sales.module.agent.service.ai.guard.AfvAiGuard;
import com.company.sales.module.agent.service.ai.run.model.AgentRunTokenUsage;
import com.company.sales.module.channel.service.agent.ChannelAgentRunService;
import com.company.sales.module.channel.service.agent.ChannelAgentSystemAccount;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 渠道模块调用对话模型的公共组件（融光版）：助手、Excel 导入、移动端意图识别、仓库速览、
 * 匹配判定、代码审查、范围对照共用。
 *
 * <p>与迁移前（{@code ChannelLlmClient} 直连 Spring AI）的区别只在**通道**：
 * 现在每次调用都是融光的一条**单轮运行**（无工具、不强制结构化，提示词由调用方按业务拼好传进去）。
 * 好处是调用统一进运行留痕与用量统计，模型/供应商配置也只有一套。
 *
 * <p>调用方是谁由 {@link AfvAiGuard#context()} 里的 caller 决定，它同时也是智能体类型，
 * 这样「调用流水」能按功能分开看。超时按调用方给的上限轮询，超了就取消运行，不让它继续烧额度。
 *
 * <p>解析失败重试 1 次、仍失败返回空、由调用方回退规则引擎——和迁移前一致。
 */
@Slf4j
@Component
public class ChannelAgentLlmClient {

    /** 失败重试次数（含首次） */
    private static final int MAX_ATTEMPTS = 2;
    /** 交互调用超时（秒） */
    private static final long TIMEOUT_SECONDS = 90;
    /**
     * 后台任务（仓库速览 / 范围识别 / 深度分析 / 匹配判定）的超时（秒）。
     *
     * <p>这些不是用户盯着界面等的交互调用，而是一次性的后台任务，大仓库跑一两分钟很正常
     * （实测速览有 68 秒的），按 90 秒掐会白白失败。交互调用（助手、移动端意图）仍用 90 秒。
     */
    public static final long BACKGROUND_TIMEOUT_SECONDS = 180;

    /** 等终态的轮询间隔（毫秒） */
    private static final long POLL_INTERVAL_MS = 300;
    /** 对话模型类型（{@code afv_ai_model.model_type}） */
    private static final int CHAT_MODEL_TYPE = 1;
    /** 没带调用方标识、或标识不在册时的兜底智能体类型 */
    private static final String FALLBACK_AGENT = "assistant";
    /** 在册的「单轮调用」智能体类型（见 {@code AiAgentRegistry.registerChannelSingleTurnAgents}） */
    private static final Set<String> SINGLE_TURN_AGENTS = Set.of(
            "assistant", "mobile_intent", "repo_analysis", "repo_match", "ai_review",
            "scope_check", "import_rows");

    /**
     * 懒加载：融光的运行时链路会反向依赖「工具」bean，而渠道有些工具又会依赖本客户端
     * （如 {@code deep_report} 工具 → 深度分析服务 → 本客户端），直接注入会形成环。
     */
    @Resource
    @org.springframework.context.annotation.Lazy
    private ChannelAgentRunService runService;
    @Resource
    private ChannelAgentSystemAccount systemAccount;
    @Resource
    private AiModelService modelService;
    @Resource
    private AfvAiGuard guard;

    /** 调用默认对话模型；失败或超时返回 null（调用方回退规则引擎） */
    public LlmResult call(String systemPrompt, String userPrompt) {
        return call(systemPrompt, userPrompt, TIMEOUT_SECONDS);
    }

    /** 指定超时的调用（后台任务用 {@link #BACKGROUND_TIMEOUT_SECONDS}） */
    public LlmResult call(String systemPrompt, String userPrompt, long timeoutSeconds) {
        if (!systemAccount.isConfigured()) {
            log.warn("[channel-agent-llm][未配置后台智能体系统账号，跳过调用]");
            return null;
        }
        String agentType = agentType();
        String runId;
        try {
            runId = runService.startText(agentType, systemPrompt, userPrompt, "单轮 · " + agentType);
        } catch (RuntimeException error) {
            log.warn("[channel-agent-llm][发起运行失败：caller={}, {}]", agentType, error.getMessage());
            return null;
        }
        long deadline = System.currentTimeMillis() + timeoutSeconds * 1000L;
        while (System.currentTimeMillis() < deadline) {
            Optional<AgentRun> terminal = runService.terminal(runId);
            if (terminal.isPresent()) {
                return result(agentType, runId, terminal.get());
            }
            sleep(POLL_INTERVAL_MS);
        }
        log.warn("[channel-agent-llm][调用超时（{} 秒），取消运行：caller={}, runId={}]",
                timeoutSeconds, agentType, runId);
        runService.cancel(runId);
        return null;
    }

    /** 运行到终态后取内容与用量 */
    private LlmResult result(String agentType, String runId, AgentRun run) {
        if (!AgentRunStatus.COMPLETED.name().equals(run.getStatus())) {
            log.warn("[channel-agent-llm][运行未完成：caller={}, status={}, {}]",
                    agentType, run.getStatus(), run.getErrorMessage());
            return null;
        }
        String content = runService.finalAssistantText(runId);
        if (StrUtil.isBlank(content)) {
            log.warn("[channel-agent-llm][运行没有产出内容：caller={}, runId={}]", agentType, runId);
            return null;
        }
        AgentRunTokenUsage usage = runService.tokens(runId);
        return new LlmResult(content, defaultModelId(), intOf(usage.getInputTokens()),
                intOf(usage.getOutputTokens()));
    }

    /** 调用模型并解析 JSON；解析失败重试 1 次，仍失败返回 value=null */
    public <T> JsonCall<T> callForJson(String systemPrompt, String userPrompt, Class<T> clazz) {
        return callForJson(systemPrompt, userPrompt, clazz, TIMEOUT_SECONDS);
    }

    /** 指定超时的 JSON 调用 */
    public <T> JsonCall<T> callForJson(String systemPrompt, String userPrompt, Class<T> clazz,
                                       long timeoutSeconds) {
        LlmResult llm = null;
        int inputTokens = 0;
        int outputTokens = 0;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            llm = call(systemPrompt, userPrompt, timeoutSeconds);
            if (llm == null) {
                return new JsonCall<>(null, null);
            }
            // 重试时累加：第一次花的 token 不能因为第二次成功而被覆盖掉
            inputTokens += llm.inputTokens() == null ? 0 : llm.inputTokens();
            outputTokens += llm.outputTokens() == null ? 0 : llm.outputTokens();
            try {
                return new JsonCall<>(JsonUtils.parseObject(extractJson(llm.content()), clazz),
                        new LlmResult(llm.content(), llm.modelId(), inputTokens, outputTokens, attempt));
            } catch (Exception error) {
                log.warn("[channel-agent-llm][解析模型 JSON 失败（第 {} 次）：{}；原始内容前 400 字：{}]",
                        attempt, error.getMessage(), StrUtil.maxLength(llm.content(), 400));
            }
        }
        // 解析最终失败：也要把用量带回去（这次是真花了 token 的）
        return new JsonCall<>(null, llm == null ? null
                : new LlmResult(llm.content(), llm.modelId(), inputTokens, outputTokens, MAX_ATTEMPTS));
    }

    /** 调用模型并解析 JSON 数组（导入按批返回）；解析失败重试 1 次 */
    public <T> JsonCall<List<T>> callForArray(String systemPrompt, String userPrompt, Class<T> clazz) {
        LlmResult llm = null;
        int inputTokens = 0;
        int outputTokens = 0;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            llm = call(systemPrompt, userPrompt);
            if (llm == null) {
                return new JsonCall<>(null, null);
            }
            inputTokens += llm.inputTokens() == null ? 0 : llm.inputTokens();
            outputTokens += llm.outputTokens() == null ? 0 : llm.outputTokens();
            try {
                String json = extractJsonArray(llm.content());
                return new JsonCall<>(JsonUtils.parseArray(json, clazz),
                        new LlmResult(llm.content(), llm.modelId(), inputTokens, outputTokens, attempt));
            } catch (Exception error) {
                log.warn("[channel-agent-llm][解析模型 JSON 数组失败（第 {} 次）：{}；原始内容前 400 字：{}]",
                        attempt, error.getMessage(), StrUtil.maxLength(llm.content(), 400));
            }
        }
        return new JsonCall<>(null, llm == null ? null
                : new LlmResult(llm.content(), llm.modelId(), inputTokens, outputTokens, MAX_ATTEMPTS));
    }

    /** 正在使用的模型显示名（没配返回 null） */
    public String currentModelName() {
        try {
            var model = modelService.getDefaultByType(CHAT_MODEL_TYPE);
            return model == null ? null : model.getName();
        } catch (RuntimeException error) {
            return null;
        }
    }

    /**
     * 正在使用的模型是否处于熔断。
     *
     * <p>给「熔断就整轮跳过」的队列用：必须只看<b>当前在用的那个模型</b>。
     * 只看「有没有任何一条熔断记录」会被历史熔断（比如换掉的旧模型）永久卡住队列。
     */
    public boolean currentModelBlocked() {
        try {
            Long modelId = defaultModelId();
            return modelId != null && guard.blocked(modelId);
        } catch (RuntimeException error) {
            return false;
        }
    }

    /** 这次调用算哪个功能：取调用方设的 caller（它同时是智能体类型） */
    private static String agentType() {
        AfvAiGuard.CallContext context = AfvAiGuard.context();
        String caller = context == null ? null : context.caller();
        if (caller == null || caller.isBlank()) {
            return FALLBACK_AGENT;
        }
        // 没在册的类型会让运行受理直接失败，退回兜底类型，至少这次调用能成
        return SINGLE_TURN_AGENTS.contains(caller) ? caller : FALLBACK_AGENT;
    }

    private Long defaultModelId() {
        try {
            var model = modelService.getDefaultByType(CHAT_MODEL_TYPE);
            return model == null ? null : model.getId();
        } catch (RuntimeException error) {
            return null;
        }
    }

    private static Integer intOf(Long value) {
        return value == null ? null : value.intValue();
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    /** 取第一个 [ 到最后一个 ] 之间的内容 */
    public static String extractJsonArray(String content) {
        String balanced = balancedBlock(content, '[', ']');
        return balanced != null ? balanced : content;
    }

    /** 取第一个 { 到最后一个 } 之间的内容 */
    public static String extractJson(String content) {
        String balanced = balancedBlock(content, '{', '}');
        return balanced != null ? balanced : content;
    }

    /**
     * 取第一个「括号配对」的块（忽略字符串里的括号）。
     * 比「第一个 { 到最后一个 }」稳：能跳过模型前面的思考文字，也不会把后面的废话一起截进来。
     */
    static String balancedBlock(String content, char open, char close) {
        if (StrUtil.isBlank(content)) {
            return null;
        }
        int start = content.indexOf(open);
        if (start < 0) {
            return null;
        }
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int index = start; index < content.length(); index++) {
            char current = content.charAt(index);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (current == '\\') {
                    escaped = true;
                } else if (current == '"') {
                    inString = false;
                }
                continue;
            }
            if (current == '"') {
                inString = true;
            } else if (current == open) {
                depth++;
            } else if (current == close) {
                depth--;
                if (depth == 0) {
                    return content.substring(start, index + 1);
                }
            }
        }
        // 没闭合（多半是被 max_tokens 截断了）：返回剩下的部分，让调用方看到真实原因
        return content.substring(start);
    }

    public record LlmResult(String content, Long modelId, Integer inputTokens, Integer outputTokens,
                            Integer attempts) {

        public LlmResult(String content, Long modelId) {
            this(content, modelId, null, null, 1);
        }

        public LlmResult(String content, Long modelId, Integer inputTokens, Integer outputTokens) {
            this(content, modelId, inputTokens, outputTokens, 1);
        }
    }

    public record JsonCall<T>(T value, LlmResult llm) {
    }
}
