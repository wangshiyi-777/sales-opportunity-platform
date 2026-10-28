package com.company.sales.module.agent.service.ai.guard;

import io.agentscope.core.message.Msg;
import io.agentscope.core.model.ChatModelBase;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.ToolSchema;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 对话助手接入熔断：熔断时不发请求、失败按类型熔断、每次调用都记流水。
 *
 * <p>放在渠道模块的测试树里（agent 模块没有测试基建），包名仍是 agent 的守卫包。
 */
class GuardedChatModelTest {

    private final List<String> log = new ArrayList<>();
    private boolean blocked = false;
    private boolean called = false;
    private boolean failWithNoBalance = false;

    /** 只用内存实现，不碰库：记录调用、按需返回熔断 */
    private final AfvAiGuard guard = new AfvAiGuard() {
        @Override
        public boolean blocked(Long modelId) {
            return blocked;
        }

        @Override
        public String blockReason(Long modelId) {
            return "余额不足";
        }

        @Override
        public void onSuccess() {
            log.add("success");
        }

        @Override
        public void onFailure(Long modelId, AfvAiGuard.FailKind kind, String reason) {
            log.add("open:" + kind);
        }

        @Override
        public void record(String caller, Long modelId, String status, AfvAiGuard.FailKind kind,
                           Integer httpStatus, String error, Integer attempt, Integer inputTokens,
                           Integer outputTokens, boolean estimated, long durationMs, LocalDateTime started) {
            log.add(status + ":" + (kind == null ? "-" : kind.name()));
        }
    };

    private final ChatModelBase delegate = new ChatModelBase() {
        @Override
        public String getModelName() {
            return "fake-model";
        }

        @Override
        protected Flux<ChatResponse> doStream(List<Msg> messages, List<ToolSchema> tools, GenerateOptions options) {
            called = true;
            return failWithNoBalance
                    ? Flux.error(new RuntimeException(
                            "Error code: 402 - {\"error\":{\"message\":\"Insufficient Balance\"}}"))
                    : Flux.empty();
        }
    };

    @Test
    void blockedModelIsNotCalled() {
        blocked = true;
        GuardedChatModel model = new GuardedChatModel(delegate, guard, 7L, "Cline", null);

        assertThrows(RuntimeException.class, () -> model.stream(List.of(), List.of(), null).blockLast());

        assertFalse(called, "熔断时不该发请求");
        assertEquals(List.of("blocked:BLOCKED"), log);
    }

    @Test
    void failureOpensBreakerAndIsRecorded() {
        failWithNoBalance = true;
        GuardedChatModel model = new GuardedChatModel(delegate, guard, 7L, "Cline", null);

        assertThrows(RuntimeException.class, () -> model.stream(List.of(), List.of(), null).blockLast());

        assertTrue(called);
        assertTrue(log.contains("failed:NO_BALANCE"), () -> "应记 NO_BALANCE 流水，实际 " + log);
        assertTrue(log.contains("open:NO_BALANCE"), () -> "402 应立刻熔断，实际 " + log);
    }

    @Test
    void successIsRecordedAndResetsFailures() {
        GuardedChatModel model = new GuardedChatModel(delegate, guard, 7L, "Cline", null);

        model.stream(List.of(), List.of(), null).blockLast();

        assertEquals(List.of("success", "succeeded:-"), log);
    }
}
