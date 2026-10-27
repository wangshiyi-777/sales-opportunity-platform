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

    /** 调模型放到独立线程里，好在超时后把控制权拿回来 */
    private final ExecutorService caller = Executors.newCachedThreadPool(runnable -> {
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
        try {
            AiModelDO model = aiModelService.getRequiredDefaultModel(AiModelTypeEnum.CHAT.getType());
            if (model == null) {
                return null;
            }
            ChatModel chatModel = aiModelService.getChatModel(model.getId());
            List<Message> messages = new ArrayList<>();
            if (StrUtil.isNotBlank(systemPrompt)) {
                messages.add(new SystemMessage(systemPrompt));
            }
            messages.add(new UserMessage(userPrompt));
            Future<ChatResponse> future = caller.submit(() -> chatModel.call(new Prompt(messages)));
            ChatResponse response;
            try {
                response = future.get(timeoutSeconds, TimeUnit.SECONDS);
            } catch (TimeoutException error) {
                future.cancel(true);
                log.warn("[ChannelLlmClient][调用大模型超时（{} 秒），放弃本次]", timeoutSeconds);
                return null;
            }
            String content = AiUtils.getChatResponseContent(response);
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
                return new LlmResult(content, model.getId(), inputTokens, outputTokens);
            }
        } catch (Exception error) {
            // 把根因也打出来：只打 message 经常看不出是密钥、额度还是响应解析问题
            Throwable root = error;
            while (root.getCause() != null && root.getCause() != root) {
                root = root.getCause();
            }
            log.warn("[ChannelLlmClient][调用大模型失败：{}；根因：{} - {}]", error.getMessage(),
                    root.getClass().getSimpleName(), StrUtil.maxLength(root.getMessage(), 300));
        }
        return null;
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
                log.warn("[ChannelLlmClient][解析模型 JSON 失败（第 {} 次）：{}]", attempt, error.getMessage());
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
                log.warn("[ChannelLlmClient][解析模型 JSON 数组失败（第 {} 次）：{}]", attempt, error.getMessage());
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
        int start = content.indexOf('[');
        int end = content.lastIndexOf(']');
        return (start >= 0 && end > start) ? content.substring(start, end + 1) : content;
    }

    /** 取第一个 { 到最后一个 } 之间的内容 */
    public static String extractJson(String content) {
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        return (start >= 0 && end > start) ? content.substring(start, end + 1) : content;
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
