package com.company.sales.module.channel.service.ai;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.ai.dal.dataobject.model.AiModelDO;
import com.company.sales.module.ai.enums.model.AiModelTypeEnum;
import com.company.sales.module.ai.service.model.AiModelService;
import com.company.sales.module.ai.util.AiUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 渠道模块调用默认对话模型的公共组件：助手与 Excel 导入共用。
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

    @Resource
    private AiModelService aiModelService;
    @Resource
    private ChannelAiGuard aiGuard;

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
            AiModelDO model = aiModelService.getRequiredDefaultModel(AiModelTypeEnum.CHAT.getType());
            if (model == null) {
                aiGuard.record(caller(), null, "failed", ChannelAiGuard.FailKind.NO_MODEL, null,
                        "没有配置默认对话模型", null, null, null, false, 0, started);
                return null;
            }
            modelId = model.getId();
            // 已熔断：不发请求，直接返回
            if (aiGuard.blocked(model.getId())) {
                aiGuard.record(caller(), model.getId(), "blocked", ChannelAiGuard.FailKind.BLOCKED, null,
                        "已熔断：" + aiGuard.blockReason(model.getId()), null, null, null, false, 0, started);
                return null;
            }
            ChatModel chatModel = aiModelService.getChatModel(model.getId());
            List<Message> messages = new ArrayList<>();
            if (StrUtil.isNotBlank(systemPrompt)) {
                messages.add(new SystemMessage(systemPrompt));
            }
            messages.add(new UserMessage(userPrompt));
            Future<ChatResponse> future = pool.submit(() -> chatModel.call(new Prompt(messages)));
            ChatResponse response;
            try {
                response = future.get(timeoutSeconds, TimeUnit.SECONDS);
            } catch (TimeoutException error) {
                future.cancel(true);
                log.warn("[ChannelLlmClient][调用大模型超时（{} 秒），放弃本次]", timeoutSeconds);
                aiGuard.record(caller(), null, "failed", ChannelAiGuard.FailKind.TIMEOUT, null,
                        "调用超时（" + timeoutSeconds + " 秒）", null, null, null, false,
                        System.currentTimeMillis() - startedMs, started);
                return null;
            }
            String content = AiUtils.getChatResponseContent(response);
            // 思考类模型常把内容放在 reasoning_content、content 为空：兜底取一次，
            // 否则会「静默返回 null」，上层只会看到「不是合法 JSON」，查不出原因
            if (StrUtil.isBlank(content)) {
                String reasoning = AiUtils.getChatResponseReasoningContent(response);
                if (StrUtil.isNotBlank(reasoning)) {
                    log.info("[ChannelLlmClient][content 为空，改用 reasoning_content（{} 字）]", reasoning.length());
                    content = reasoning;
                }
            }
            if (StrUtil.isNotBlank(content)) {
                // 模型不返回用量时按字符数估算（中文约 2 字符 1 token），保证额度统计能生效
                Integer inputTokens = promptTokens(response);
                if (inputTokens == null) {
                    inputTokens = estimateTokens(systemPrompt) + estimateTokens(userPrompt);
                }
                Integer outputTokens = completionTokens(response);
                if (outputTokens == null) {
                    outputTokens = estimateTokens(content);
                }
                boolean estimated = promptTokens(response) == null || completionTokens(response) == null;
                aiGuard.onSuccess();
                aiGuard.record(caller(), model.getId(), "succeeded", null, null, null, null,
                        inputTokens, outputTokens, estimated, System.currentTimeMillis() - startedMs, started);
                return new LlmResult(content, model.getId(), inputTokens, outputTokens);
            }
            // 走到这里说明模型返回了，但 content 和 reasoning_content 都是空的
            String raw = StrUtil.maxLength(String.valueOf(response), 400);
            log.warn("[ChannelLlmClient][模型返回内容为空；响应前 400 字：{}]", raw);
            aiGuard.record(caller(), model.getId(), "failed", ChannelAiGuard.FailKind.EMPTY, null,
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
            ChannelAiGuard.FailKind kind = ChannelAiGuard.classify(error);
            aiGuard.record(caller(), modelId, "failed", kind, ChannelAiGuard.httpStatus(error),
                    ChannelAiGuard.rootMessage(error), null, null, null, false,
                    System.currentTimeMillis() - startedMs, started);
            aiGuard.onFailure(modelId, kind, ChannelAiGuard.rootMessage(error));
        }
        return null;
    }

    private static String caller() {
        ChannelAiGuard.CallContext context = ChannelAiGuard.context();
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
                aiGuard.record(caller(), llm.modelId(), "failed", ChannelAiGuard.FailKind.PARSE, null,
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
                aiGuard.record(caller(), llm.modelId(), "failed", ChannelAiGuard.FailKind.PARSE, null,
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

    /** 用量统计（拿不到就返回 null，不影响主流程） */
    private static Integer promptTokens(ChatResponse response) {
        return usage(response, true);
    }

    private static Integer completionTokens(ChatResponse response) {
        return usage(response, false);
    }

    private static Integer usage(ChatResponse response, boolean prompt) {
        try {
            var usage = response.getMetadata() == null ? null : response.getMetadata().getUsage();
            if (usage == null) {
                return null;
            }
            return prompt ? usage.getPromptTokens() : usage.getCompletionTokens();
        } catch (RuntimeException error) {
            return null;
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
