package com.company.sales.module.agent.service.ai.run;

import com.company.sales.module.agent.service.ai.run.model.AgentEventEnvelope;
import com.company.sales.module.agent.service.ai.run.model.CommittedAgentEvent;
import reactor.core.publisher.Mono;

import java.util.Optional;

/** Owner-fenced reactive event journal. */
public interface AgentEventJournal {

    Mono<Optional<CommittedAgentEvent>> appendOwned(
            String runId,
            String ownerInstanceId,
            long ownerEpoch,
            AgentEventEnvelope event);
}
