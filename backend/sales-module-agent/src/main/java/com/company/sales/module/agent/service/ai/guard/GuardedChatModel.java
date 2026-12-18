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

    /** 助手在调用监控里的默认调用方标识（没指定 caller 时用） */
    public static final String CALLER = "assistant";

    private final ChatModelBase delegate;
    private final AfvAiGuard guard;
    private final Long modelId;
    private final String modelName;
    private final String caller;
    private final int contextWindowSize;

    public GuardedChatModel(ChatModelBase delegate, AfvAiGuard guard, Long modelId, String modelName,
                            Integer configuredContextWindow) {
        this(delegate, guard, modelId, modelName, configuredContextWindow, CALLER);
    }

    /**
     * @param caller 调用监控里的调用方标识：传运行的智能体类型（如 {@code repo_deep_module}），
     *               这样「调用流水」能按功能分开看；不传则记成 {@code assistant}
     */
    public GuardedChatModel(ChatModelBase delegate, AfvAiGuard guard, Long modelId, String modelName,
                            Integer configuredContextWindow, String caller) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        this.guard = Objects.requireNonNull(guard, "guard must not be null");
        this.modelId = modelId;
        this.modelName = modelName;
        this.caller = caller == null || caller.isBlank() ? CALLER : caller;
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
            guard.record(caller, modelId, "blocked", AfvAiGuard.FailKind.BLOCKED, null,
                    "已熔断：" + guard.blockReason(modelId), null, null, null, false, 0, started);
            return Flux.error(new IllegalStateException(reason));
        }
        // 用量随流式分片回来（一般在最后一片）：攒下来，完成时一起记进流水，
        // 否则「调用流水」里的 token 一直是空的，按额度的门控也就形同虚设
        int[] tokens = new int[2];
        return delegate.stream(messages, tools, options)
                .doOnNext(response -> {
                    if (response == null || response.getUsage() == null) {
                        return;
                    }
                    io.agentscope.core.model.ChatUsage usage = response.getUsage();
                    if (usage.getInputTokens() > 0) {
                        tokens[0] = usage.getInputTokens();
                    }
                    if (usage.getOutputTokens() > 0) {
                        tokens[1] = usage.getOutputTokens();
                    }
                })
                .doOnComplete(() -> {
                    guard.onSuccess(modelId);
                    guard.record(caller, modelId, "succeeded", null, null, null, null,
                            tokens[0] > 0 ? tokens[0] : null, tokens[1] > 0 ? tokens[1] : null,
                            false, System.currentTimeMillis() - startedMs, started);
                })
                .doOnError(error -> {
                    AfvAiGuard.FailKind kind = AfvAiGuard.classify(error);
                    guard.record(caller, modelId, "failed", kind, AfvAiGuard.httpStatus(error),
                            AfvAiGuard.rootMessage(error), null, null, null, false,
                            System.currentTimeMillis() - startedMs, started);
                    guard.onFailure(modelId, kind, AfvAiGuard.rootMessage(error));
                });
    }

    private String displayName() {
        return modelName == null || modelName.isBlank() ? "模型 #" + modelId : modelName;
    }
}
