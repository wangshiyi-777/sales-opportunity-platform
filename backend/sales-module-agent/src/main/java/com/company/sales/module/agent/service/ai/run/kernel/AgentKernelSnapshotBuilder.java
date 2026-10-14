package com.company.sales.module.agent.service.ai.run.kernel;

import com.company.sales.module.agent.service.ai.agentscope.kernel.AgentKernelSpec;

public interface AgentKernelSnapshotBuilder {

    AgentKernelSnapshot build(AgentKernelSnapshotPayload payload);

    AgentKernelSnapshot build(AgentKernelSpec spec);
}
