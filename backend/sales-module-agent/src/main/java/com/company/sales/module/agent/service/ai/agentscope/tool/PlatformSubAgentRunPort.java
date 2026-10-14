package com.company.sales.module.agent.service.ai.agentscope.tool;

import reactor.core.publisher.Mono;

public interface PlatformSubAgentRunPort {

    Mono<PlatformSubAgentRun> start(PlatformSubAgentCommand command);

    Mono<PlatformSubAgentRun> awaitCompletion(PlatformSubAgentRun childRun);

    Mono<Void> cancelChildren(String parentRunId);
}
