package com.company.sales.module.agent.service.ai.agentscope.context;

public record ProjectContext(Long projectId) {

    public ProjectContext {
        projectId = ContextValues.requirePositive(projectId, "projectId");
    }
}
