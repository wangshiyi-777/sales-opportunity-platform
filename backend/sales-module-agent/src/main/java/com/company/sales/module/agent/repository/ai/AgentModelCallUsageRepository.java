package com.company.sales.module.agent.repository.ai;

import com.company.sales.module.agent.entity.ai.AgentModelCallUsage;
import com.company.sales.module.agent.enums.ai.AgentModelCallStatus;
import com.company.sales.module.agent.service.ai.run.model.AgentRunTokenUsage;
import com.company.sales.module.agent.service.ai.run.model.NormalizedModelUsage;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Synchronous transactional boundary for the durable model-call usage ledger. */
public interface AgentModelCallUsageRepository {

    void startCall(String runId, String modelCallId, String provider, String modelCode);

    boolean completeCall(
            String runId, String modelCallId, NormalizedModelUsage usage);

    boolean failCall(
            String runId, String modelCallId, AgentModelCallStatus status);

    /**
     * Claims ready rows. The owner is a per-attempt fencing token and must not be
     * reused for a later reclaim by the same process.
     */
    List<AgentModelCallUsage> claimSettlementBatch(
            String claimOwner, Duration claimLease, int limit);

    boolean markSettled(
            long usageId, String claimOwner, String downstreamSettlementId);

    boolean releaseSettlementForRetry(
            long usageId,
            String claimOwner,
            Instant nextAttemptAt,
            String sanitizedError);

    boolean markRunUsageSettledIfAllCallsSettled(String runId);

    /**
     * 一次运行累计的 token 用量（按运行编号汇总）。给渠道侧的模块级 token 门控用。
     */
    AgentRunTokenUsage sumTokensByRun(String runId);
}
