package com.company.sales.module.agent.service.ai.guard;

import io.agentscope.core.model.ChatModelBase;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.ToolSchema;
import io.agentscope.core.message.Msg;
import reactor.core.publisher.Flux;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * 把对话助手（AgentScope）的模型调用接进 {@link AfvAiGuard}：
 * 已熔断就不发请求，每次调用都记流水，失败按类型判定是否熔断。
 *
 * <p>以前助手是直接调模型、绕过熔断的：key 没额度时它不会停，一路报错也不会出现在调用监控里。
 */
public final class GuardedChatModel extends ChatModelBase {

    /** 助手在调用监控里的调用方标识 */
    public static final String CALLER = "assistant";

    private final ChatModelBase delegate;
    private final AfvAiGuard guard;
    private final Long modelId;
    private final String modelName;
    private final int contextWindowSize;

    public GuardedChatModel(ChatModelBase delegate, AfvAiGuard guard, Long modelId, String modelName,
                            Integer configuredContextWindow) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        this.guard = Objects.requireNonNull(guard, "guard must not be null");
        this.modelId = modelId;
        this.modelName = modelName;
        this.contextWindowSize = configuredContextWindow != null && configuredContextWindow > 0
                ? configuredContextWindow
                : delegate.getContextWindowSize();
    }

    @Override
    public String getModelName() {
        return delegate.getModelName();
    }

    @Override
    public int getContextWindowSize() {
        return contextWindowSize;
    }

    @Override
    public boolean supportsNativeStructuredOutput() {
        return delegate.supportsNativeStructuredOutput();
    }

    @Override
    public boolean supportsNativeStructuredOutputWithTools() {
        return delegate.supportsNativeStructuredOutputWithTools();
    }

    @Override
    protected Flux<ChatResponse> doStream(
            List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
        LocalDateTime started = LocalDateTime.now();
        long startedMs = System.currentTimeMillis();
        // 已熔断：不发请求，直接失败（错误信息里带上模型名和原因，页面上看得懂）
        if (guard.blocked(modelId)) {
            String reason = "AI 调用已暂停（" + displayName() + "：" + guard.blockReason(modelId) + "）";
            guard.record(CALLER, modelId, "blocked", AfvAiGuard.FailKind.BLOCKED, null,
                    "已熔断：" + guard.blockReason(modelId), null, null, null, false, 0, started);
            return Flux.error(new IllegalStateException(reason));
        }
        return delegate.stream(messages, tools, options)
                .doOnComplete(() -> {
                    guard.onSuccess();
                    guard.record(CALLER, modelId, "succeeded", null, null, null, null, null, null, false,
                            System.currentTimeMillis() - startedMs, started);
                })
                .doOnError(error -> {
                    AfvAiGuard.FailKind kind = AfvAiGuard.classify(error);
                    guard.record(CALLER, modelId, "failed", kind, AfvAiGuard.httpStatus(error),
                            AfvAiGuard.rootMessage(error), null, null, null, false,
                            System.currentTimeMillis() - startedMs, started);
                    guard.onFailure(modelId, kind, AfvAiGuard.rootMessage(error));
                });
    }

    private String displayName() {
        return modelName == null || modelName.isBlank() ? "模型 #" + modelId : modelName;
    }
}
