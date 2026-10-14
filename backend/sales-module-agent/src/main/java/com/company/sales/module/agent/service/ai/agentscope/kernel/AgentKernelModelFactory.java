package com.company.sales.module.agent.service.ai.agentscope.kernel;

@FunctionalInterface
public interface AgentKernelModelFactory {
    OwnedChatModel create(AgentKernelSpec spec);
}
