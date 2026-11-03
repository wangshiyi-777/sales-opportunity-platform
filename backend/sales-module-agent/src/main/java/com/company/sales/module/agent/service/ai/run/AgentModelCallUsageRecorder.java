package com.company.sales.module.agent.service.ai.run;

import com.company.sales.module.agent.repository.ai.AgentModelCallUsageRepository;
import com.company.sales.module.agent.service.ai.run.model.NormalizedModelUsage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * 模型调用用量的「独立事务」记录器。
 *
 * <p>用量是留痕，绝不该连累运行。以前用量直接写在「运行事件」那件事务里
 * （见 {@code MySqlAgentEventRepository#recordModelCallUsage}），而底层
 * {@code AgentModelCallUsageRepository#startCall} 自己也是 {@code @Transactional}：
 * 一旦记用量抛错，Spring 会把外层事务标成 rollback-only，即使调用方 catch 住，
 * 提交时仍会 {@code UnexpectedRollbackException} 把运行事件一起回滚。
 *
 * <p>这里把用量放到 {@link Propagation#REQUIRES_NEW} 的独立事务里提交，与运行事件解耦。
 * 注意：调用方必须在**运行事件事务提交之后**（如 {@code afterCommit}）才调用本类，
 * 否则 {@code startCall} 会去锁同一行 run（外层事务已持有该行锁）而互相等待。
 */
@Component
@RequiredArgsConstructor
public class AgentModelCallUsageRecorder {

    private final AgentModelCallUsageRepository usageRepository;

    /** 记录一次模型调用的开始（独立事务） */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordStart(String runId, String modelCallId, String provider, String modelCode) {
        usageRepository.startCall(
                Objects.requireNonNull(runId, "runId must not be null"),
                Objects.requireNonNull(modelCallId, "modelCallId must not be null"),
                provider,
                modelCode);
    }

    /** 记录一次模型调用的结束与用量（独立事务） */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordComplete(String runId, String modelCallId, NormalizedModelUsage usage) {
        usageRepository.completeCall(
                Objects.requireNonNull(runId, "runId must not be null"),
                Objects.requireNonNull(modelCallId, "modelCallId must not be null"),
                Objects.requireNonNull(usage, "usage must not be null"));
    }
}
