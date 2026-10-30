package com.company.sales.module.agent.service.ai.agentscope;

import com.company.sales.module.agent.entity.ai.AiModel;
import com.company.sales.module.agent.service.ai.agentscope.kernel.AgentKernelModelFactory;
import com.company.sales.module.agent.service.ai.agentscope.kernel.AgentKernelSpec;
import com.company.sales.module.agent.service.ai.agentscope.kernel.OwnedChatModel;
import com.company.sales.module.agent.service.ai.guard.AfvAiGuard;
import com.company.sales.module.agent.service.ai.guard.GuardedChatModel;
import com.company.sales.module.agent.service.ai.provider.AiProviderService;
import com.company.sales.module.agent.service.ai.provider.AiProviderService.AgentScopeModelProvision;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public final class AgentScopeModelFactory implements AgentKernelModelFactory {

    private final AiProviderService aiProviderService;
    private final AfvAiGuard aiGuard;

    @Override
    public OwnedChatModel create(AgentKernelSpec spec) {
        AgentScopeModelProvision provision = aiProviderService.provisionAgentScopeModel(spec.model());
        // 助手也要进熔断与调用流水：key 没额度时直接停，不要一路报错还烧额度。
        // 调用方按智能体类型记，这样「调用流水」能分清是哪个功能花的
        AiModel model = spec.model();
        GuardedChatModel guarded = new GuardedChatModel(
                provision.model(), aiGuard, model.getId(), model.getName(), model.getContextWindow(),
                spec.agentDefinitionStableKey());
        OwnedChatModel ownedModel = OwnedChatModel.owned(guarded);
        if (spec.key().modelConfigFingerprint().equals(provision.modelConfigFingerprint())) {
            return ownedModel;
        }
        IllegalStateException changed = new IllegalStateException(
                "AgentScope provider configuration changed while creating the kernel model");
        try {
            ownedModel.close();
        } catch (Throwable closeFailure) {
            changed.addSuppressed(closeFailure);
        }
        throw changed;
    }

    public String modelConfigFingerprint(AiModel model) {
        return aiProviderService.agentScopeModelFingerprint(model);
    }
}
