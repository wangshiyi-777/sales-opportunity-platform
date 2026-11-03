package com.company.sales.module.agent.repository.ai;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.company.sales.module.agent.entity.ai.AgentEvent;
import com.company.sales.module.agent.entity.ai.AgentRun;
import com.company.sales.module.agent.enums.ai.AgentModelCallStatus;
import com.company.sales.module.agent.enums.ai.AgentRunStatus;
import com.company.sales.module.agent.enums.ai.AgentRuntimeErrorCode;
import com.company.sales.module.agent.mapper.ai.AgentEventMapper;
import com.company.sales.module.agent.mapper.ai.AgentModelCallUsageMapper;
import com.company.sales.module.agent.mapper.ai.AgentRunMapper;
import com.company.sales.module.agent.service.ai.run.AgentEventEnvelopeSanitizer;
import com.company.sales.module.agent.service.ai.run.AgentModelCallUsageRecorder;
import com.company.sales.module.agent.service.ai.run.model.AgentEventEnvelope;
import com.company.sales.module.agent.service.ai.run.model.CommittedAgentEvent;
import com.company.sales.module.agent.service.ai.run.model.NormalizedModelUsage;
import com.company.sales.module.agent.service.ai.run.model.RunTerminalRequest;
import com.company.sales.module.agent.service.ai.run.model.SystemTerminalActor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** MySQL row-lock implementation of the durable event transaction port. */
@Repository
@Slf4j
@RequiredArgsConstructor
public class MySqlAgentEventRepository implements AgentEventRepository {

    private static final Set<AgentRunStatus> OWNED_TERMINAL_SOURCE =
            Set.of(AgentRunStatus.RUNNING);

    /** 模型调用的起止事件类型（AgentScope 侧的原样事件名） */
    private static final String MODEL_CALL_START = "MODEL_CALL_START";
    private static final String MODEL_CALL_END = "MODEL_CALL_END";

    private final AgentRunMapper runMapper;
    private final AgentEventMapper eventMapper;
    private final AgentModelCallUsageMapper usageMapper;
    private final AgentModelCallUsageRecorder usageRecorder;
    private final ObjectMapper objectMapper;
    private final AgentEventEnvelopeSanitizer sanitizer;

    @Override
    @Transactional
    public Optional<CommittedAgentEvent> appendOwnedTx(
            String runId,
            String ownerInstanceId,
            long ownerEpoch,
            AgentEventEnvelope event) {
        requireOwnerArguments(runId, ownerInstanceId, ownerEpoch);
        Objects.requireNonNull(event, "event must not be null");

        AgentRun run = runMapper.selectByRunIdForUpdate(runId);
        LocalDateTime databaseNow = runMapper.selectDatabaseNow();
        if (!isCurrentOwner(run, ownerInstanceId, ownerEpoch, databaseNow)) {
            return Optional.empty();
        }
        AgentEventEnvelope safeEvent = sanitize(event);
        long sequence = requireNextSequence(run);
        advanceSequence(run, sequence + 1, databaseNow);
        AgentEvent inserted = insertEvent(run, sequence, safeEvent, databaseNow);
        return Optional.of(toCommitted(inserted, safeEvent, databaseNow));
    }

    @Override
    @Transactional
    public Optional<CommittedAgentEvent> terminateOwnedTx(
            RunTerminalRequest request,
            String ownerInstanceId,
            long ownerEpoch) {
        Objects.requireNonNull(request, "request must not be null");
        requireOwnerArguments(request.runId(), ownerInstanceId, ownerEpoch);

        AgentRun run = runMapper.selectByRunIdForUpdate(request.runId());
        LocalDateTime databaseNow = runMapper.selectDatabaseNow();
        if (!OWNED_TERMINAL_SOURCE.equals(request.expectedStatuses())
                || !isCurrentOwner(run, ownerInstanceId, ownerEpoch, databaseNow)) {
            return Optional.empty();
        }
        return Optional.of(insertTerminal(run, request, databaseNow));
    }

    @Override
    @Transactional
    public Optional<CommittedAgentEvent> terminateSystemTx(
            RunTerminalRequest request,
            SystemTerminalActor actor) {
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(actor, "actor must not be null");

        AgentRun run = runMapper.selectByRunIdForUpdate(request.runId());
        LocalDateTime databaseNow = runMapper.selectDatabaseNow();
        if (!systemTransitionAllowed(run, request, actor, databaseNow)) {
            return Optional.empty();
        }
        return Optional.of(insertTerminal(run, request, databaseNow));
    }

    @Override
    public ReplaySnapshot loadReplaySnapshot(String runId) {
        String safeRunId = requireRunId(runId);
        AgentRun run = runMapper.selectByRunId(safeRunId);
        if (run == null) {
            throw new IllegalArgumentException("Agent run does not exist: " + safeRunId);
        }
        Long nextSequence = run.getNextSequence();
        if (nextSequence == null || nextSequence < 1) {
            throw new IllegalStateException(
                    "Agent run has an invalid next sequence: " + safeRunId);
        }
        return new ReplaySnapshot(nextSequence - 1, run.getTerminalSequence());
    }

    @Override
    public List<CommittedAgentEvent> loadReplayPage(
            String runId,
            long afterSequence,
            long throughSequence,
            int limit) {
        String safeRunId = requireRunId(runId);
        if (afterSequence < 0) {
            throw new IllegalArgumentException("afterSequence must not be negative");
        }
        if (throughSequence < afterSequence) {
            throw new IllegalArgumentException(
                    "throughSequence must not precede afterSequence");
        }
        if (limit <= 0 || limit > 1000) {
            throw new IllegalArgumentException("limit must be between 1 and 1000");
        }
        if (throughSequence == afterSequence) {
            return List.of();
        }

        List<AgentEvent> rows = eventMapper.selectReplayRange(
                safeRunId, afterSequence, throughSequence, limit);
        if (rows.isEmpty()) {
            throw replayGap(safeRunId, afterSequence + 1, null);
        }
        List<CommittedAgentEvent> committed = new ArrayList<>(rows.size());
        long expected = afterSequence + 1;
        for (AgentEvent row : rows) {
            if (!Objects.equals(row.getSequenceNo(), expected)) {
                throw replayGap(safeRunId, expected, row.getSequenceNo());
            }
            committed.add(toCommitted(row));
            expected++;
        }
        return List.copyOf(committed);
    }

    private boolean isCurrentOwner(
            AgentRun run,
            String ownerInstanceId,
            long ownerEpoch,
            LocalDateTime databaseNow) {
        return run != null
                && AgentRunStatus.RUNNING.name().equals(run.getStatus())
                && Objects.equals(run.getOwnerInstanceId(), ownerInstanceId)
                && Objects.equals(run.getOwnerEpoch(), ownerEpoch)
                && run.getLeaseUntil() != null
                && run.getLeaseUntil().isAfter(databaseNow);
    }

    private boolean systemTransitionAllowed(
            AgentRun run,
            RunTerminalRequest request,
            SystemTerminalActor actor,
            LocalDateTime databaseNow) {
        if (run == null) {
            return false;
        }
        AgentRunStatus current = parseStatus(run.getStatus());
        if (!request.expectedStatuses().equals(Set.of(current))) {
            return false;
        }
        return switch (actor) {
            case CANCELLATION_COORDINATOR ->
                    current == AgentRunStatus.CANCEL_REQUESTED
                            && request.terminalStatus() == AgentRunStatus.CANCELLED;
            case CONFIRMATION_EXPIRER ->
                    current == AgentRunStatus.WAITING_CONFIRMATION
                            && run.getWaitExpiresAt() != null
                            && !run.getWaitExpiresAt().isAfter(databaseNow)
                            && request.terminalStatus() == AgentRunStatus.CANCELLED;
            case OWNER_RECONCILER ->
                    run.getLeaseUntil() != null
                            && !run.getLeaseUntil().isAfter(databaseNow)
                            && ((current == AgentRunStatus.RUNNING
                                    && request.terminalStatus() == AgentRunStatus.FAILED
                                    && request.errorCode() == AgentRuntimeErrorCode.OWNER_LOST)
                                || (current == AgentRunStatus.CANCEL_REQUESTED
                                    && request.terminalStatus() == AgentRunStatus.CANCELLED));
        };
    }

    private CommittedAgentEvent insertTerminal(
            AgentRun run,
            RunTerminalRequest request,
            LocalDateTime databaseNow) {
        AgentEventEnvelope safeEnvelope = sanitize(request.terminalEnvelope());
        validateTerminalIdentity(run, safeEnvelope);
        long sequence = requireNextSequence(run);
        AgentEvent inserted = insertEvent(
                run, sequence, safeEnvelope, databaseNow);

        int updated = runMapper.update(null, new LambdaUpdateWrapper<AgentRun>()
                .eq(AgentRun::getId, run.getId())
                .eq(AgentRun::getStatus, run.getStatus())
                .set(AgentRun::getNextSequence, sequence + 1)
                .set(AgentRun::getTerminalSequence, sequence)
                .set(AgentRun::getTerminalOutputType,
                        request.terminalOutputType().getCode())
                .set(AgentRun::getStatus, request.terminalStatus().name())
                .set(AgentRun::getFinishedAt, databaseNow)
                .set(AgentRun::getErrorCode,
                        request.errorCode() == null ? null : request.errorCode().getCode())
                .set(AgentRun::getErrorMessage, request.errorMessage())
                .set(AgentRun::getWaitingReplyId, null)
                .set(AgentRun::getWaitingToolCallId, null)
                .set(AgentRun::getWaitingToolName, null)
                .set(AgentRun::getWaitExpiresAt, null)
                .set(AgentRun::getUpdateTime, databaseNow));
        if (updated != 1) {
            throw new IllegalStateException(
                    "Agent terminal update did not affect exactly one row");
        }
        usageMapper.finishAllStartedForRun(
                run.getRunId(),
                request.terminalStatus() == AgentRunStatus.CANCELLED
                        ? AgentModelCallStatus.CANCELLED.name()
                        : AgentModelCallStatus.FAILED.name(),
                databaseNow);
        return toCommitted(inserted, safeEnvelope, databaseNow);
    }

    private AgentEvent insertEvent(
            AgentRun run,
            long sequence,
            AgentEventEnvelope envelope,
            LocalDateTime databaseNow) {
        boolean publishRequired = envelope.outputType() != null;
        AgentEvent row = AgentEvent.builder()
                .runId(run.getRunId())
                .sequenceNo(sequence)
                .schemaVersion(1)
                .rawEventId(envelope.rawEventId())
                .rawEventType(envelope.rawEventType())
                .source(envelope.source())
                .replyId(envelope.replyId())
                .blockId(envelope.blockId())
                .toolCallId(envelope.toolCallId())
                .parentToolCallId(envelope.parentToolCallId())
                .agentName(envelope.agentName())
                .outputType(envelope.outputType())
                .payloadJson(envelope.payloadJson(objectMapper))
                .eventCreatedAt(toDatabaseTime(envelope.createdAt()))
                .publishRequired(publishRequired)
                .publishStatus(publishRequired ? "PENDING" : "NOT_REQUIRED")
                .nextPublishAttemptAt(publishRequired ? databaseNow : null)
                .createTime(databaseNow)
                .build();
        if (eventMapper.insert(row) != 1) {
            throw new IllegalStateException(
                    "Agent event insert did not affect exactly one row");
        }
        deferModelCallUsage(run, envelope);
        return row;
    }

    /**
     * 把「记用量」推迟到运行事件事务提交之后，再放进独立事务里写。
     *
     * <p>用量是留痕，绝不能连累运行事件：以前 {@code recordModelCallUsage} 直接在本事务里调
     * {@code usageRepository.startCall(...)}，而它自己是 {@code @Transactional}。它一旦抛错，
     * Spring 会把外层事务标成 rollback-only——即便这里 catch 住，提交时仍会
     * {@code UnexpectedRollbackException}，把这条运行事件一起回滚。
     *
     * <p>所以：事件仍写在本事务里；用量改到 {@code afterCommit}（事务已提交、run 行锁已释放）
     * 再走 {@link AgentModelCallUsageRecorder} 的 REQUIRES_NEW 独立事务。记不上只告警。
     */
    private void deferModelCallUsage(AgentRun run, AgentEventEnvelope envelope) {
        String replyId = envelope.replyId();
        String type = envelope.rawEventType();
        if (replyId == null || replyId.isBlank()
                || (!MODEL_CALL_START.equals(type) && !MODEL_CALL_END.equals(type))) {
            return;
        }
        String runId = run.getRunId();
        String snapshot = run.getAgentDefinitionSnapshotJson();
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            // 没有活动事务（理论上不会走到）：直接记，出错也只告警
            recordModelCallUsage(runId, snapshot, envelope);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                recordModelCallUsage(runId, snapshot, envelope);
            }
        });
    }

    /**
     * 记一次模型调用的用量（在运行事件事务提交之后、独立事务里执行）。
     *
     * <p>用量是留痕，记失败不该把运行弄挂：出异常只告警。
     */
    private void recordModelCallUsage(String runId, String agentDefinitionSnapshotJson,
                                      AgentEventEnvelope envelope) {
        String replyId = envelope.replyId();
        if (replyId == null || replyId.isBlank()) {
            return;
        }
        String type = envelope.rawEventType();
        try {
            if (MODEL_CALL_START.equals(type)) {
                ModelIdentity identity = modelIdentity(agentDefinitionSnapshotJson);
                if (identity != null) {
                    usageRecorder.recordStart(
                            runId, replyId, identity.provider(), identity.modelCode());
                }
            } else if (MODEL_CALL_END.equals(type)) {
                usageRecorder.recordComplete(runId, replyId, modelUsage(envelope));
            }
        } catch (RuntimeException failure) {
            log.warn("[recordModelCallUsage][记录失败：runId={}, type={}, replyId={}, {}]",
                    runId, type, replyId, failure.getMessage());
        }
    }

    /** 供应商 / 模型代号从该 run 的内核快照取（事件里没有这两个字段）。 */
    private ModelIdentity modelIdentity(String snapshot) {
        if (snapshot == null || snapshot.isBlank()) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(snapshot);
            String provider = textOrNull(node, "provider");
            String modelCode = textOrNull(node, "modelCode");
            return provider == null || modelCode == null
                    ? null
                    : new ModelIdentity(provider, modelCode);
        } catch (JsonProcessingException invalidSnapshot) {
            log.warn("[modelIdentity][内核快照解析失败：{}]", invalidSnapshot.getMessage());
            return null;
        }
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.path(field);
        return value != null && value.isTextual() && !value.textValue().isBlank()
                ? value.textValue()
                : null;
    }

    /**
     * 从 {@code MODEL_CALL_END} 的载荷里取用量。
     *
     * <p>供应商没回用量时**不记 0**（记 0 会让「按运行累加用量」的门控失效）：
     * token 置空，并在 {@code usage_json} 里标记，交给上层按「未知」处理。
     */
    private NormalizedModelUsage modelUsage(AgentEventEnvelope envelope) {
        JsonNode payload = envelope.payload();
        JsonNode usage = payload == null ? null : payload.path("usage");
        Long input = tokenOrNull(usage, "inputTokens");
        Long output = tokenOrNull(usage, "outputTokens");
        long inputValue = input == null ? 0L : input;
        long outputValue = output == null ? 0L : output;
        if (inputValue == 0L && outputValue == 0L) {
            return new NormalizedModelUsage(
                    null, null, null, null, "{\"estimated\":true,\"missingUsage\":true}");
        }
        return new NormalizedModelUsage(
                input, output, null, tokenOrNull(usage, "cachedTokens"),
                usage == null ? null : usage.toString());
    }

    private static Long tokenOrNull(JsonNode usage, String field) {
        if (usage == null || !usage.isObject()) {
            return null;
        }
        JsonNode value = usage.path(field);
        return value.isIntegralNumber() ? value.asLong() : null;
    }

    private record ModelIdentity(String provider, String modelCode) {
    }

    private void advanceSequence(
            AgentRun run, long nextSequence, LocalDateTime databaseNow) {
        int updated = runMapper.update(null, new LambdaUpdateWrapper<AgentRun>()
                .eq(AgentRun::getId, run.getId())
                .eq(AgentRun::getStatus, AgentRunStatus.RUNNING.name())
                .set(AgentRun::getNextSequence, nextSequence)
                .set(AgentRun::getUpdateTime, databaseNow));
        if (updated != 1) {
            throw new IllegalStateException(
                    "Agent sequence update did not affect exactly one row");
        }
    }

    private void validateTerminalIdentity(AgentRun run, AgentEventEnvelope envelope) {
        if (run.getParentRunId() == null) {
            if (envelope.parentToolCallId() != null || envelope.agentName() != null) {
                throw new IllegalArgumentException(
                        "Root terminal envelope must not carry child identity");
            }
        } else if (!Objects.equals(run.getParentToolCallId(), envelope.parentToolCallId())
                || !Objects.equals(run.getAgentName(), envelope.agentName())) {
            throw new IllegalArgumentException(
                    "Child terminal envelope identity does not match the run");
        }
    }

    private CommittedAgentEvent toCommitted(
            AgentEvent row,
            AgentEventEnvelope envelope,
            LocalDateTime databaseNow) {
        return new CommittedAgentEvent(
                row.getId(), row.getRunId(), row.getSequenceNo(), envelope,
                databaseNow.toInstant(ZoneOffset.UTC));
    }

    private CommittedAgentEvent toCommitted(AgentEvent row) {
        AgentEventEnvelope envelope = new AgentEventEnvelope(
                row.getRawEventId(),
                row.getRawEventType(),
                row.getSource(),
                row.getReplyId(),
                row.getBlockId(),
                row.getToolCallId(),
                row.getParentToolCallId(),
                row.getAgentName(),
                row.getOutputType(),
                replayPayload(row),
                requireDatabaseInstant(row.getEventCreatedAt(), "eventCreatedAt", row));
        return new CommittedAgentEvent(
                requirePositive(row.getId(), "id", row),
                row.getRunId(),
                requirePositive(row.getSequenceNo(), "sequenceNo", row),
                envelope,
                requireDatabaseInstant(row.getCreateTime(), "createTime", row));
    }

    private JsonNode replayPayload(AgentEvent row) {
        if (row.getPayloadJson() == null) {
            throw new IllegalStateException(
                    "Agent event payload is missing: eventId=" + row.getId());
        }
        try {
            JsonNode payload = objectMapper.readTree(row.getPayloadJson());
            if (payload == null) {
                throw new IllegalStateException(
                        "Agent event payload is empty: eventId=" + row.getId());
            }
            return payload;
        } catch (JsonProcessingException invalidPayload) {
            throw new IllegalStateException(
                    "Agent event payload is invalid: eventId=" + row.getId(),
                    invalidPayload);
        }
    }

    private Instant requireDatabaseInstant(
            LocalDateTime value, String field, AgentEvent row) {
        if (value == null) {
            throw new IllegalStateException(
                    "Agent event " + field + " is missing: eventId=" + row.getId());
        }
        return value.toInstant(ZoneOffset.UTC);
    }

    private long requirePositive(Long value, String field, AgentEvent row) {
        if (value == null || value <= 0) {
            throw new IllegalStateException(
                    "Agent event " + field + " is invalid: eventId=" + row.getId());
        }
        return value;
    }

    private IllegalStateException replayGap(
            String runId, long expected, Long actual) {
        return new IllegalStateException(
                "Committed Agent event sequence gap: runId=" + runId
                        + ", expected=" + expected
                        + (actual == null ? "" : ", actual=" + actual));
    }

    private long requireNextSequence(AgentRun run) {
        Long sequence = run.getNextSequence();
        if (sequence == null || sequence < 1) {
            throw new IllegalStateException(
                    "Agent run has an invalid next sequence: " + run.getRunId());
        }
        return sequence;
    }

    private AgentRunStatus parseStatus(String status) {
        try {
            return AgentRunStatus.valueOf(status);
        } catch (RuntimeException invalid) {
            throw new IllegalStateException("Agent run has an invalid status: " + status, invalid);
        }
    }

    private void requireOwnerArguments(
            String runId, String ownerInstanceId, long ownerEpoch) {
        requireRunId(runId);
        if (ownerInstanceId == null || ownerInstanceId.isBlank()) {
            throw new IllegalArgumentException("ownerInstanceId must not be blank");
        }
        if (ownerEpoch <= 0) {
            throw new IllegalArgumentException("ownerEpoch must be positive");
        }
    }

    private String requireRunId(String runId) {
        if (runId == null || runId.isBlank()) {
            throw new IllegalArgumentException("runId must not be blank");
        }
        return runId;
    }

    private AgentEventEnvelope sanitize(AgentEventEnvelope envelope) {
        return new AgentEventEnvelope(
                envelope.rawEventId(),
                envelope.rawEventType(),
                envelope.source(),
                envelope.replyId(),
                envelope.blockId(),
                envelope.toolCallId(),
                envelope.parentToolCallId(),
                envelope.agentName(),
                envelope.outputType(),
                sanitizer.sanitize(envelope.payload()),
                envelope.createdAt());
    }

    private LocalDateTime toDatabaseTime(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
