package com.company.sales.module.agent.service.ai.agentscope.kernel;

import com.company.sales.module.agent.config.AgentScopeV2Properties;
import com.company.sales.module.agent.enums.ai.StructuredOutputLevel;
import com.company.sales.module.agent.service.ai.agentscope.state.AgentScopeShutdownRecoveryBridge;
import com.company.sales.module.agent.service.ai.agentscope.state.StateStoreFailureGuard;
import com.company.sales.module.agent.service.ai.agentscope.state.StateStoreGuardedChatModel;
import com.company.sales.module.agent.service.ai.agentscope.skill.AgentScopeSkillRegistry;
import com.company.sales.module.agent.service.ai.agentscope.workspace.AgentWorkspaceBaseStore;
import com.company.sales.module.agent.service.ai.agentscope.permission.AgentToolPermissionPolicy;
import com.company.sales.module.agent.service.ai.agentscope.permission.ToolExecutionMode;
import io.agentscope.core.formatter.JsonSchema;
import io.agentscope.core.formatter.ResponseFormat;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.state.AgentStateStore;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.tool.ToolkitConfig;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.IsolationScope;
import io.agentscope.harness.agent.filesystem.remote.store.BaseStore;
import io.agentscope.harness.agent.filesystem.spec.RemoteFilesystemSpec;
import io.agentscope.harness.agent.memory.compaction.CompactionConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Component
@Slf4j
public final class AgentScopeHarnessFactory {
    private static final int COMPACTION_TRIGGER_PERCENT = 80;

    /** 只用来把 outputSchema 文本解析成 Map，不参与业务序列化 */
    private static final com.fasterxml.jackson.databind.ObjectMapper SCHEMA_MAPPER =
            new com.fasterxml.jackson.databind.ObjectMapper();

    private final AgentKernelModelFactory modelFactory;
    private final AgentKernelToolRegistry toolRegistry;
    private final AgentStateStore stateStore;
    private final StateStoreFailureGuard failures;
    private final AgentScopeShutdownRecoveryBridge shutdownRecoveryBridge;
    private final AgentScopeSkillRegistry skillRegistry;
    private final BaseStore workspaceStore;

    @Autowired
    public AgentScopeHarnessFactory(
            AgentKernelModelFactory modelFactory,
            AgentKernelToolRegistry toolRegistry,
            AgentStateStore stateStore,
            StateStoreFailureGuard failures,
            AgentScopeShutdownRecoveryBridge shutdownRecoveryBridge,
            ObjectProvider<AgentScopeSkillRegistry> skillRegistries,
            ObjectProvider<AgentWorkspaceBaseStore> workspaceStores) {
        this(
                modelFactory,
                toolRegistry,
                stateStore,
                failures,
                shutdownRecoveryBridge,
                skillRegistries.getIfAvailable(AgentScopeHarnessFactory::disabledSkillRegistry),
                workspaceStores.getIfAvailable());
    }

    AgentScopeHarnessFactory(
            AgentKernelModelFactory modelFactory,
            AgentKernelToolRegistry toolRegistry,
            AgentStateStore stateStore,
            StateStoreFailureGuard failures,
            AgentScopeShutdownRecoveryBridge shutdownRecoveryBridge,
            AgentScopeSkillRegistry skillRegistry) {
        this(modelFactory, toolRegistry, stateStore, failures, shutdownRecoveryBridge,
                skillRegistry, null);
    }

    AgentScopeHarnessFactory(
            AgentKernelModelFactory modelFactory,
            AgentKernelToolRegistry toolRegistry,
            AgentStateStore stateStore,
            StateStoreFailureGuard failures,
            AgentScopeShutdownRecoveryBridge shutdownRecoveryBridge,
            AgentScopeSkillRegistry skillRegistry,
            BaseStore workspaceStore) {
        this.modelFactory = Objects.requireNonNull(modelFactory, "modelFactory must not be null");
        this.toolRegistry = Objects.requireNonNull(toolRegistry, "toolRegistry must not be null");
        this.stateStore = Objects.requireNonNull(stateStore, "stateStore must not be null");
        this.failures = Objects.requireNonNull(failures, "failures must not be null");
        this.shutdownRecoveryBridge = Objects.requireNonNull(
                shutdownRecoveryBridge, "shutdownRecoveryBridge must not be null");
        this.skillRegistry = Objects.requireNonNull(
                skillRegistry, "skillRegistry must not be null");
        this.workspaceStore = workspaceStore;
    }

    public AgentScopeHarnessFactory(
            AgentKernelModelFactory modelFactory,
            AgentKernelToolRegistry toolRegistry,
            AgentStateStore stateStore,
            StateStoreFailureGuard failures,
            AgentScopeShutdownRecoveryBridge shutdownRecoveryBridge) {
        this(
                modelFactory,
                toolRegistry,
                stateStore,
                failures,
                shutdownRecoveryBridge,
                disabledSkillRegistry(),
                null);
    }

    public AgentKernelResource create(AgentKernelSpec spec) {
        Objects.requireNonNull(spec, "spec must not be null");
        OwnedChatModel ownedModel = Objects.requireNonNull(
                modelFactory.create(spec), "modelFactory returned null");
        AgentKernelToolkitResources toolResources = null;
        HarnessAgent agent = null;
        try {
            Toolkit toolkit = new Toolkit(ToolkitConfig.builder()
                    .parallel(true)
                    .build());
            toolResources = Objects.requireNonNull(
                    toolRegistry.register(spec, toolkit), "toolRegistry returned null resources");
            if (!toolkit.getToolNames().equals(spec.toolWhitelist())) {
                throw new IllegalStateException(
                        "Tool registry result does not match kernel whitelist: registered="
                                + toolkit.getToolNames() + ", expected=" + spec.toolWhitelist());
            }
            Integer contextWindow = resolveContextWindow(
                    spec.model().getContextWindow(), ownedModel.model().getContextWindowSize());
            HarnessAgent.Builder builder = HarnessAgent.builder()
                    .agentId(spec.agentDefinitionStableKey())
                    .name(spec.agentName())
                    .description(spec.description())
                    .sysPrompt(spec.systemPrompt())
                    .model(new StateStoreGuardedChatModel(
                            ownedModel.model(), failures, contextWindow))
                    .stateStore(stateStore)
                    .toolkit(toolkit)
                    .permissionContext(AgentToolPermissionPolicy.contextFor(
                            toolkit, ToolExecutionMode.DEFAULT))
                    .middleware(shutdownRecoveryBridge)
                    .compaction(compactionConfig(contextWindow))
                    .maxIters(spec.maxIters())
                    .disableFilesystemTools()
                    .disableShellTool()
                    .disableMemoryTools()
                    .disableMemoryHooks()
                    .disableSessionPersistence()
                    .disableWorkspaceContext()
                    .disableAtPathExpansion()
                    .disableSubagents()
                    .disableDynamicSubagents()
                    .disableToolsConfig();
            if (workspaceStore != null) {
                builder.filesystem(new RemoteFilesystemSpec(workspaceStore)
                        .isolationScope(IsolationScope.USER));
            } else {
                builder.disableDefaultWorkspaceSkills();
            }
            if (skillRegistry.enabled()) {
                builder.skillRepositories(skillRegistry.repositories());
            }
            if (workspaceStore != null || skillRegistry.enabled()) {
                builder.skillsEnabled(true);
            } else {
                builder.disableDynamicSkills()
                        .skillsEnabled(false);
            }
            GenerateOptions structuredOutput = structuredOutputOptions(spec);
            if (structuredOutput != null) {
                builder.generateOptions(structuredOutput);
            }
            agent = builder.build();
            removeUnlistedHarnessTools(agent.getToolkit(), spec.toolWhitelist());
            return new AgentKernelResource(agent, ownedModel, toolResources);
        } catch (Throwable failure) {
            Throwable accumulated = failure;
            if (agent != null) {
                HarnessAgent builtAgent = agent;
                accumulated = AgentKernelResource.closeAndAccumulate(
                        accumulated, builtAgent::close);
            }
            if (toolResources != null) {
                accumulated = AgentKernelResource.closeAndAccumulate(accumulated, toolResources::close);
            }
            accumulated = AgentKernelResource.closeAndAccumulate(accumulated, ownedModel::close);
            AgentKernelResource.rethrow(accumulated);
            throw new AssertionError("unreachable");
        }
    }

    private void removeUnlistedHarnessTools(Toolkit toolkit, Set<String> whitelist) {
        Set<String> builtIns = new HashSet<>(toolkit.getToolNames());
        builtIns.removeAll(whitelist);
        builtIns.forEach(toolkit::removeTool);
        if (!toolkit.getToolNames().equals(whitelist)) {
            throw new IllegalStateException(
                    "Harness toolkit does not match kernel whitelist after built-in removal: actual="
                            + toolkit.getToolNames() + ", expected=" + whitelist);
        }
    }

    /**
     * 结构化交卷：只对「配了 outputSchema」的智能体生效，按模型能力档位选怎么要求模型。
     *
     * <p>放在 **agent 的 generateOptions** 上（不是模型的默认设置），否则上下文压缩做摘要时
     * 会一起继承 response_format。{@code prompt_only} 档不配——schema 已经在提示词里。
     */
    private static GenerateOptions structuredOutputOptions(AgentKernelSpec spec) {
        String schemaText = spec.outputSchema();
        if (schemaText == null || schemaText.isBlank()) {
            return null;
        }
        StructuredOutputLevel level = StructuredOutputLevel.parse(
                spec.model().getStructuredOutputLevel());
        if (level == StructuredOutputLevel.JSON_OBJECT) {
            return GenerateOptions.builder()
                    .responseFormat(ResponseFormat.jsonObject())
                    .build();
        }
        if (level == StructuredOutputLevel.JSON_SCHEMA) {
            JsonSchema schema = jsonSchema(spec.agentDefinitionStableKey(), schemaText);
            if (schema != null) {
                return GenerateOptions.builder()
                        .responseFormat(ResponseFormat.jsonSchema(schema))
                        .build();
            }
            // outputSchema 不是合法 JSON 对象：退回 json_object，至少还要求模型交 JSON，
            // 不让整轮运行因为「schema 发不出去」直接起不来。
            log.warn("[structuredOutputOptions][outputSchema 规范化失败，退回 json_object：agent={}]",
                    spec.agentDefinitionStableKey());
            return GenerateOptions.builder()
                    .responseFormat(ResponseFormat.jsonObject())
                    .build();
        }
        return null;
    }

    /**
     * 把 outputSchema 规范化成严格模式能接受的形状后发给模型。
     *
     * <p>严格模式要求每个 object 都带 {@code additionalProperties:false}、且 {@code required}
     * 覆盖全部属性；智能体手写的 schema 常常不合规，这里递归补齐（见
     * {@link StrictJsonSchemaNormalizer}）。规范化不了（不是合法 JSON 对象）时返回 {@code null}，
     * 由调用方退回 {@code json_object}。
     */
    @SuppressWarnings("unchecked")
    private static JsonSchema jsonSchema(String name, String schemaText) {
        try {
            Map<String, Object> parsed = SCHEMA_MAPPER.readValue(schemaText, Map.class);
            Map<String, Object> normalized = StrictJsonSchemaNormalizer.normalize(parsed);
            if (normalized == null) {
                // schema 含自由对象、或不是合法 JSON 对象：严格模式发不出去，交给调用方退回 json_object
                log.warn("[jsonSchema][outputSchema 无法规范化为严格模式，退回 json_object：agent={}]", name);
                return null;
            }
            return JsonSchema.builder().name(name).schema(normalized).strict(true).build();
        } catch (Exception invalidSchema) {
            log.warn("[jsonSchema][outputSchema 不是合法 JSON 对象，退回 json_object：{}]",
                    invalidSchema.getMessage());
            return null;
        }
    }

    static CompactionConfig compactionConfig(Integer contextWindow) {        if (contextWindow == null || contextWindow <= 0) {
            return CompactionConfig.builder().build();
        }
        int triggerTokens = Math.max(
                1,
                (int) ((long) contextWindow * COMPACTION_TRIGGER_PERCENT / 100));
        return CompactionConfig.builder()
                .triggerMessages(0)
                .triggerTokens(triggerTokens)
                .build();
    }

    static Integer resolveContextWindow(Integer configuredContextWindow, int modelContextWindow) {
        if (configuredContextWindow != null && configuredContextWindow > 0) {
            return configuredContextWindow;
        }
        return modelContextWindow > 0 ? modelContextWindow : null;
    }

    private static AgentScopeSkillRegistry disabledSkillRegistry() {
        return new AgentScopeSkillRegistry(new AgentScopeV2Properties());
    }
}
