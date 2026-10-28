package com.company.sales.module.channel.service.ai;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.agent.service.ai.guard.AfvAiGuard;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.deepseek.DeepSeekAssistantMessage;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 渠道模块调用对话模型的公共组件：助手、Excel 导入、移动端意图识别共用。
 *
 * <p>模型配置只认「AI 供应商 / 供应商与模型」页面那一套（{@code afv_ai_model} + {@code afv_api_config}），
 * 不再退回芋道自带的 {@code ai_model}——业务里只有这一套配置，两套并存只会互相误导。
 *
 * <p>温度由模型配置决定（这里不传 options）；解析失败时重试 1 次，仍失败返回空、由调用方回退规则引擎。
 * 单次调用有超时，避免模型卡住导致草稿一直停在「解析中」。
 */
@Slf4j
@Component
public class ChannelLlmClient {

    /** 失败重试次数（含首次） */
    private static final int MAX_ATTEMPTS = 2;
    /** 单次调用超时（秒） */
    private static final long TIMEOUT_SECONDS = 90;
    /**
     * 后台任务（仓库速览 / 范围识别 / 深度分析 / 匹配判定）的超时（秒）。
     *
     * <p>这些不是用户盯着界面等的交互调用，而是一次性的后台任务，大仓库跑一两分钟很正常
     * （实测速览有 68 秒的），按 90 秒掐会白白失败。交互调用（助手、移动端意图）仍用 90 秒。
     */
    public static final long BACKGROUND_TIMEOUT_SECONDS = 180;
    /**
     * HTTP 层超时（秒）。
     *
     * <p>必须显式设置：Spring AI 的 {@code OpenAiChatOptions} 默认只给 <b>60 秒</b>
     * （{@code AbstractOpenAiOptions.DEFAULT_TIMEOUT}），它会被塞进 OkHttp 的 {@code callTimeout}。
     * 带思考的模型（如 deepseek-v4.1-flash）经常跑 60 秒以上，超时后 OkHttp 自己取消请求，
     * 抛出来的却是「stream was reset: CANCEL」——看起来像网关掐连接，其实是客户端超时。
     *
     * <p>这里放宽到 5 分钟，让真正的上限由上面的 {@link #TIMEOUT_SECONDS} 兜着：
     * 超时时能报出「调用超时（90 秒）」，而不是这句查不出原因的 CANCEL。
     */
    private static final long HTTP_TIMEOUT_SECONDS = 300;
    /** 模型连接缓存上限：键里带了密钥摘要，换 key 会生成新键，靠上限淘汰旧的 */
    private static final int MODEL_CACHE_LIMIT = 16;

    @Resource
    private AfvAiGuard aiGuard;
    @Resource
    private JdbcTemplate jdbcTemplate;

    /** 调模型放到独立线程里，好在超时后把控制权拿回来。
     *  用固定上限（评审：大批超时时 newCachedThreadPool 会越积越多） */
    private final ExecutorService pool = Executors.newFixedThreadPool(8, runnable -> {
        Thread thread = new Thread(runnable, "channel-llm-call");
        thread.setDaemon(true);
        return thread;
    });

    /** 调用默认对话模型；失败或超时返回 null（调用方回退规则引擎） */
    public LlmResult call(String systemPrompt, String userPrompt) {
        return call(systemPrompt, userPrompt, TIMEOUT_SECONDS);
    }

    /** 指定超时的调用（AI Review 用 120 秒） */
    public LlmResult call(String systemPrompt, String userPrompt, long timeoutSeconds) {
        LocalDateTime started = LocalDateTime.now();
        long startedMs = System.currentTimeMillis();
        Long modelId = null;
        try {
            // 优先用「AI 供应商 / 供应商与模型」页面配的那套（afv_ai_model + afv_api_config）；
            // 没有才退回 yudao 的 ai_model（两套配置是分开的，页面配的是前者）
            Resolved resolved = resolveChatModel();
            if (resolved == null) {
                aiGuard.record(caller(), null, "failed", AfvAiGuard.FailKind.NO_MODEL, null,
                        "没有可用的对话模型（请在「AI 供应商 / 供应商与模型」里配置并启用）", null, null, null, false, 0, started);
                return null;
            }
            modelId = resolved.modelId();
            // 已熔断：不发请求，直接返回
            if (aiGuard.blocked(modelId)) {
                aiGuard.record(caller(), modelId, "blocked", AfvAiGuard.FailKind.BLOCKED, null,
                        "已熔断：" + aiGuard.blockReason(modelId), null, null, null, false, 0, started);
                return null;
            }
            ChatModel chatModel = resolved.model();
            List<Message> messages = new ArrayList<>();
            if (StrUtil.isNotBlank(systemPrompt)) {
                messages.add(new SystemMessage(systemPrompt));
            }
            messages.add(new UserMessage(userPrompt));
            Future<StreamedAnswer> future = pool.submit(() -> streamAnswer(chatModel, new Prompt(messages)));
            StreamedAnswer answer;
            try {
                answer = future.get(timeoutSeconds, TimeUnit.SECONDS);
            } catch (TimeoutException error) {
                future.cancel(true);
                log.warn("[ChannelLlmClient][调用大模型超时（{} 秒），放弃本次]", timeoutSeconds);
                aiGuard.record(caller(), null, "failed", AfvAiGuard.FailKind.TIMEOUT, null,
                        "调用超时（" + timeoutSeconds + " 秒）", null, null, null, false,
                        System.currentTimeMillis() - startedMs, started);
                return null;
            }
            String content = answer.content();
            // 思考类模型常把内容放在 reasoning_content、content 为空：兜底取一次，
            // 否则会「静默返回 null」，上层只会看到「不是合法 JSON」，查不出原因
            if (StrUtil.isBlank(content)) {
                if (StrUtil.isNotBlank(answer.reasoning())) {
                    log.info("[ChannelLlmClient][content 为空，改用 reasoning_content（{} 字）]",
                            answer.reasoning().length());
                    content = answer.reasoning();
                }
            }
            if (StrUtil.isNotBlank(content)) {
                // 模型不返回用量时按字符数估算（中文约 2 字符 1 token），保证额度统计能生效
                Integer inputTokens = answer.promptTokens();
                if (inputTokens == null) {
                    inputTokens = estimateTokens(systemPrompt) + estimateTokens(userPrompt);
                }
                Integer outputTokens = answer.completionTokens();
                if (outputTokens == null) {
                    outputTokens = estimateTokens(content);
                }
                boolean estimated = answer.promptTokens() == null || answer.completionTokens() == null;
                aiGuard.onSuccess();
                aiGuard.record(caller(), modelId, "succeeded", null, null, null, null,
                        inputTokens, outputTokens, estimated, System.currentTimeMillis() - startedMs, started);
                return new LlmResult(content, modelId, inputTokens, outputTokens);
            }
            // 走到这里说明模型返回了，但 content 和 reasoning_content 都是空的
            String raw = StrUtil.maxLength(String.valueOf(answer), 400);
            log.warn("[ChannelLlmClient][模型返回内容为空；响应前 400 字：{}]", raw);
            aiGuard.record(caller(), modelId, "failed", AfvAiGuard.FailKind.EMPTY, null,
                    "模型返回内容为空；响应前 400 字：" + raw, null, null, null, false,
                    System.currentTimeMillis() - startedMs, started);
            return null;
        } catch (Exception error) {
            // 把根因也打出来：只打 message 经常看不出是密钥、额度还是响应解析问题
            Throwable root = error;
            while (root.getCause() != null && root.getCause() != root) {
                root = root.getCause();
            }
            log.warn("[ChannelLlmClient][调用大模型失败：{}；根因：{} - {}]", error.getMessage(),
                    root.getClass().getSimpleName(), StrUtil.maxLength(root.getMessage(), 300));
            AfvAiGuard.FailKind kind = AfvAiGuard.classify(error);
            aiGuard.record(caller(), modelId, "failed", kind, AfvAiGuard.httpStatus(error),
                    AfvAiGuard.rootMessage(error), null, null, null, false,
                    System.currentTimeMillis() - startedMs, started);
            aiGuard.onFailure(modelId, kind, AfvAiGuard.rootMessage(error));
        }
        return null;
    }

    /** 解析结果：用哪个模型、它的编号与显示名 */
    private record Resolved(ChatModel model, Long modelId, String modelName) {
    }

    /** 模型缓存：key = 配置来源 + 模型标识 + 地址 + 密钥摘要（换 key 也会生成新键，不必重启） */
    private final Map<String, ChatModel> modelCache = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 取「AI 供应商 / 供应商与模型」页面配置的对话模型（{@code afv_ai_model} + {@code afv_api_config}）。
     *
     * <p>选法和 agent 模块的 {@code AiModelService.getDefaultByType} 一致：先看标了「默认」的那条，
     * 没有默认再退而取第一个启用的（按 sort、id）。<b>不能只按 id 取第一个</b>——页面上常常同时开着
     * 好几个模型（比如 DeepSeek 官方 + Cline），按 id 取会静默用错那一个。
     */
    private Resolved resolveChatModel() {
        List<Map<String, Object>> models = queryChatModels(true);
        if (models.isEmpty()) {
            models = queryChatModels(false);
        }
        if (models.isEmpty()) {
            return null;
        }
        Map<String, Object> model = models.get(0);
        Long modelId = ((Number) model.get("id")).longValue();
        String modelName = model.get("name") == null ? null : String.valueOf(model.get("name"));
        String code = String.valueOf(model.get("code"));
        Long configId = model.get("api_config_id") == null ? null
                : ((Number) model.get("api_config_id")).longValue();
        List<Map<String, Object>> configs = configId == null ? List.of()
                : jdbcTemplate.queryForList("SELECT api_url, api_key, auto_append_v1_path FROM afv_api_config"
                        + " WHERE deleted = b'0' AND id = ?", configId);
        if (configs.isEmpty()) {
            log.warn("[ChannelLlmClient][模型({}) 没关联可用的 API 配置]", modelId);
            return null;
        }
        Map<String, Object> config = configs.get(0);
        String url = String.valueOf(config.get("api_url"));
        String key = com.company.sales.framework.mybatis.core.type.PrefixedEncryptTypeHandler
                .decrypt(String.valueOf(config.get("api_key")));
        boolean appendV1 = !Boolean.FALSE.equals(config.get("auto_append_v1_path"));
        if (appendV1 && !url.endsWith("/v1")) {
            url = url.endsWith("/") ? url + "v1" : url + "/v1";
        }
        String cacheKey = "afv|" + configId + "|" + code + "|" + url + "|k=" + keyDigest(key);
        ChatModel cached = modelCache.get(cacheKey);
        if (cached == null) {
            cached = org.springframework.ai.openai.OpenAiChatModel.builder()
                    .options(org.springframework.ai.openai.OpenAiChatOptions.builder()
                            .apiKey(key).baseUrl(url).model(code).streamUsage(true)
                            // 不设的话 Spring AI 默认 60 秒就掐，见 HTTP_TIMEOUT_SECONDS
                            .timeout(java.time.Duration.ofSeconds(HTTP_TIMEOUT_SECONDS))
                            .build())
                    .build();
            if (modelCache.size() >= MODEL_CACHE_LIMIT) {
                modelCache.clear();
            }
            modelCache.put(cacheKey, cached);
        }
        return new Resolved(cached, modelId, modelName);
    }

    /** 查启用的对话模型；onlyDefault=true 时只取标了「默认」的 */
    private List<Map<String, Object>> queryChatModels(boolean onlyDefault) {
        try {
            return jdbcTemplate.queryForList(
                    "SELECT id, name, code, api_config_id FROM afv_ai_model"
                            + " WHERE deleted = b'0' AND status = 1 AND model_type = 1"
                            + (onlyDefault ? " AND default_model = 1" : "")
                            + " ORDER BY sort, id LIMIT 1");
        } catch (RuntimeException error) {
            log.warn("[ChannelLlmClient][读「供应商与模型」配置失败：{}]", error.getMessage());
            return List.of();
        }
    }

    /** 密钥摘要：只进缓存键，明文不进内存里的键（换了 key 缓存键就变，不必重启） */
    private static String keyDigest(String key) {
        if (StrUtil.isBlank(key)) {
            return "none";
        }
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(key.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder text = new StringBuilder();
            for (int index = 0; index < 4; index++) {
                text.append(String.format("%02x", digest[index]));
            }
            return text.toString();
        } catch (Exception error) {
            return Integer.toHexString(key.hashCode());
        }
    }

    /** 正在使用的模型显示名（没配返回 null） */
    public String currentModelName() {
        try {
            Resolved resolved = resolveChatModel();
            return resolved == null ? null : resolved.modelName();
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
            Resolved resolved = resolveChatModel();
            return resolved != null && aiGuard.blocked(resolved.modelId());
        } catch (RuntimeException error) {
            return false;
        }
    }

    /** 流式回答的汇总结果 */
    private record StreamedAnswer(String content, String reasoning, Integer promptTokens, Integer completionTokens) {
    }

    /**
     * 统一走流式，再把分片拼成完整回答。
     *
     * <p>为什么不直接 {@code chatModel.call()}：像 Cline 这类网关只在流式下返回标准格式，
     * 非流式会把响应套一层 {@code {"data":{...}}}，Spring AI 在顶层找不到 {@code choices}，
     * 只会报「choices is not set」——看起来像模型坏了，其实是响应被包了一层。
     */
    private static StreamedAnswer streamAnswer(ChatModel chatModel, Prompt prompt) {
        StringBuilder content = new StringBuilder();
        StringBuilder reasoning = new StringBuilder();
        Integer[] usage = new Integer[2];
        chatModel.stream(prompt).toStream().forEach(chunk -> {
            if (chunk == null) {
                return;
            }
            if (chunk.getResult() != null && chunk.getResult().getOutput() != null) {
                AssistantMessage output = chunk.getResult().getOutput();
                if (StrUtil.isNotBlank(output.getText())) {
                    content.append(output.getText());
                }
                String delta = reasoningOf(output);
                if (StrUtil.isNotBlank(delta)) {
                    reasoning.append(delta);
                }
            }
            if (chunk.getMetadata() != null && chunk.getMetadata().getUsage() != null) {
                var used = chunk.getMetadata().getUsage();
                if (used.getPromptTokens() != null) {
                    usage[0] = used.getPromptTokens();
                }
                if (used.getCompletionTokens() != null) {
                    usage[1] = used.getCompletionTokens();
                }
            }
        });
        return new StreamedAnswer(content.toString(), reasoning.toString(), usage[0], usage[1]);
    }

    /** 取思考类模型的分片 reasoning_content（content 常为空） */
    private static String reasoningOf(AssistantMessage output) {
        if (output instanceof DeepSeekAssistantMessage deepSeek) {
            return deepSeek.getReasoningContent();
        }
        return MapUtil.getStr(output.getMetadata(), "reasoningContent");
    }

    private static String caller() {
        AfvAiGuard.CallContext context = AfvAiGuard.context();
        return context == null ? "unknown" : context.caller();
    }

    /** 调用模型并解析 JSON；解析失败重试 1 次，仍失败返回 value=null */
    public <T> JsonCall<T> callForJson(String systemPrompt, String userPrompt, Class<T> clazz) {
        return callForJson(systemPrompt, userPrompt, clazz, TIMEOUT_SECONDS);
    }

    /** 指定超时的 JSON 调用 */
    public <T> JsonCall<T> callForJson(String systemPrompt, String userPrompt, Class<T> clazz, long timeoutSeconds) {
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
                String raw = StrUtil.maxLength(llm.content(), 400);
                log.warn("[ChannelLlmClient][解析模型 JSON 失败（第 {} 次）：{}；原始内容前 400 字：{}]",
                        attempt, error.getMessage(), raw);
                aiGuard.record(caller(), llm.modelId(), "failed", AfvAiGuard.FailKind.PARSE, null,
                        "模型返回的不是合法 JSON；原始内容前 400 字：" + raw, attempt,
                        inputTokens, outputTokens, false, 0, LocalDateTime.now());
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
                String raw = StrUtil.maxLength(llm.content(), 400);
                log.warn("[ChannelLlmClient][解析模型 JSON 数组失败（第 {} 次）：{}；原始内容前 400 字：{}]",
                        attempt, error.getMessage(), raw);
                aiGuard.record(caller(), llm.modelId(), "failed", AfvAiGuard.FailKind.PARSE, null,
                        "模型返回的不是合法 JSON 数组；原始内容前 400 字：" + raw, attempt,
                        inputTokens, outputTokens, false, 0, LocalDateTime.now());
            }
        }
        return new JsonCall<>(null, llm == null ? null
                : new LlmResult(llm.content(), llm.modelId(), inputTokens, outputTokens, MAX_ATTEMPTS));
    }

    /** 按字符数估算 token（估算值，仅用于额度统计） */
    private static int estimateTokens(String text) {
        return StrUtil.isBlank(text) ? 0 : Math.max(1, text.length() / 2);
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
