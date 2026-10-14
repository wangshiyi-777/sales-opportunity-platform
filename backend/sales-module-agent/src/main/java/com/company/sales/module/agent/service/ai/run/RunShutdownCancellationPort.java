package com.company.sales.module.agent.service.ai.run;

import reactor.core.publisher.Mono;

@FunctionalInterface
public interface RunShutdownCancellationPort {
    Mono<Void> request(String runId);
}
