package com.company.sales.module.agent.service.ai.agentscope.kernel;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.company.sales.module.agent.config.AgentScopeV2Properties;
import com.company.sales.module.agent.config.ai.AiAgentDefinition;
import com.company.sales.module.agent.controller.ai.vo.AiChatReqVO;
import com.company.sales.module.agent.entity.ai.AiModel;
import com.company.sales.module.agent.service.ai.AiAgentService;
import com.company.sales.module.agent.service.ai.AiToolConfigService;
import com.company.sales.module.agent.service.ai.ToolExecutor;
import com.company.sales.module.agent.service.ai.agentscope.AgentScopeModelFactory;
import com.company.sales.module.agent.service.ai.agentscope.context.ProjectContext;
import com.company.sales.module.agent.service.ai.agentscope.mcp.AgentScopeMcpRegistry;
import com.company.sales.module.agent.service.ai.agentscope.permission.ToolExecutionMode;
import com.company.sales.module.agent.service.ai.agentscope.tool.AgentScopeToolSchema;
import com.company.sales.module.agent.service.ai.run.kernel.AgentKernelSnapshotPayload;
import com.company.sales.module.agent.service.ai.run.kernel.ToolManifestSnapshot;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Creates immutable root and platform-child Harness kernel specifications. */
@Component
public final class AgentKernelSpecFactory {

    public static final String DEFAULT_AGENT_KEY = "ai_assistant_agent";
    public static final String TOOL_WHITELIST_VERSION = "afv-tools-v2";
    public static final String OWNER_USER_ID_VARIABLE = "agentWorkspaceUserId";
    public static final String MCP_CONFIG_FINGERPRINT_VARIABLE = "agentMcpConfigFingerprint";
    public static final String TOOL_EXECUTION_MODE_VARIABLE = "agentToolExecutionMode";
    private final AiAgentService agentService;
    private final AiToolConfigService toolConfigService;
    private final AgentScopeModelFactory modelFactory;
    private final AgentScopeV2Properties properties;
    private final ObjectMapper objectMapper;
    private final AgentScopeMcpRegistry mcpRegistry;

    @Autowired
    public AgentKernelSpecFactory(
            AiAgentService agentService,
            AiToolConfigService toolConfigService,
            AgentScopeModelFactory modelFactory,
            AgentScopeV2Properties properties,
            ObjectMapper objectMapper,
            AgentScopeMcpRegistry mcpRegistry) {
        this.agentService = Objects.requireNonNull(agentService, "agentService must not be null");
        this.toolConfigService = Objects.requireNonNull(
                toolConfigService, "toolConfigService must not be null");
        this.modelFactory = Objects.requireNonNull(modelFactory, "modelFactory must not be null");
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.mcpRegistry = Objects.requireNonNull(mcpRegistry, "mcpRegistry must not be null");
    }

    public AgentKernelSpecFactory(
            AiAgentService agentService,
            AiToolConfigService toolConfigService,
            AgentScopeModelFactory modelFactory,
            AgentScopeV2Properties properties,
            ObjectMapper objectMapper) {
        this(
                agentService,
                toolConfigService,
                modelFactory,
                properties,
                objectMapper,
                new AgentScopeMcpRegistry(properties, objectMapper));
    }

    public AgentKernelSpec createRoot(AiChatReqVO request, AiModel model, String systemPrompt) {
        return createRoot(request, model, systemPrompt, null);
    }

    public AgentKernelSpec createRoot(
            AiChatReqVO request,
            AiModel model,
            String systemPrompt,
            Long ownerUserId) {
        Objects.requireNonNull(request, "request must not be null");
        String requestedType = normalize(request.getAgentType());
        String definitionKey = requestedType == null ? DEFAULT_AGENT_KEY : requestedType;
        AiAgentDefinition definition = requestedType == null
                ? null
                : agentService.getRequiredByType(requestedType);
        String agentName = definition == null
                ? DEFAULT_AGENT_KEY
                : requireText(definition.getName(), "agent.name");
        ToolSelection tools = selectTools(
                requestedType,
                request.getEnabledTools(),
                request.getEnabledMcpTools(),
                ownerUserId);
        Map<String, String> promptVariables = new LinkedHashMap<>(
                AgentPromptVariables.fromRequest(request));
        promptVariables.put(
                TOOL_EXECUTION_MODE_VARIABLE,
                ToolExecutionMode.parse(request.getToolExecutionMode()).name());
        if (ownerUserId != null) {
            promptVariables.put(OWNER_USER_ID_VARIABLE, String.valueOf(ownerUserId));
            String mcpFingerprint = mcpRegistry.userConfigurationFingerprint(ownerUserId);
            if (mcpFingerprint != null && !mcpFingerprint.isBlank()) {
                promptVariables.put(MCP_CONFIG_FINGERPRINT_VARIABLE, mcpFingerprint);
            }
        }
        return create(
                model,
                definitionKey,
                agentName,
                "AgentScope Harness kernel for " + agentName,
                systemPrompt,
                promptVariables,
                tools,
                modelFactory.modelConfigFingerprint(model),
                definition == null ? null : definition.getOutputSchema(),
                definition == null ? null : definition.getMaxIters());
    }

    public AgentKernelSpec createChild(
            AgentKernelSpec parent,
            AiAgentDefinition.SubAgentToolDef subAgent,
            ProjectContext project,
            Map<String, Object> input) {
        Objects.requireNonNull(parent, "parent must not be null");
        Objects.requireNonNull(subAgent, "subAgent must not be null");
        String childType = requireText(subAgent.getRefAgentType(), "subAgent.refAgentType");
        AiAgentDefinition definition = agentService.getRequiredByType(childType);
        String prompt = normalize(subAgent.getSystemPromptOverride());
        if (prompt == null) {
            prompt = requireText(definition.getSystemPrompt(), "subAgent.systemPrompt");
        }
        String instruction = normalize(subAgent.getInstructionOverride());
        if (instruction == null) {
            instruction = normalize(definition.getInstructionTemplate());
        }
        Map<String, String> variables = AgentPromptVariables.forChild(
                parent.promptVariables(), project, input);
        prompt = AgentPromptVariables.render(prompt, variables);
        if (instruction != null) {
            prompt = prompt + "\n\n" + AgentPromptVariables.render(instruction, variables);
        }
        ToolSelection tools = selectTools(childType, null, null, ownerUserId(parent));
        String agentName = normalize(subAgent.getToolName());
        if (agentName == null) {
            agentName = requireText(definition.getName(), "subAgent.name");
        }
        return create(
                parent.model(),
                childType,
                agentName,
                requireText(subAgent.getDescription(), "subAgent.description"),
                prompt,
                variables,
                tools,
                parent.key().modelConfigFingerprint(),
                null,
                null);
    }

    /** Rebuilds the exact persisted whitelist after verifying every live tool contract. */
    public AgentKernelSpec restore(
            AgentKernelSnapshotPayload payload,
            AiModel model,
            String modelFingerprint) {
        Objects.requireNonNull(payload, "payload must not be null");
        Objects.requireNonNull(model, "model must not be null");
        String definitionKey = payload.agentDefinitionStableKey();
        String agentType = DEFAULT_AGENT_KEY.equals(definitionKey) ? null : definitionKey;
        Long ownerUserId = ownerUserId(payload.promptVariables());
        ToolSelection available = selectTools(agentType, null, null, ownerUserId);
        Map<String, AgentKernelToolManifest> availableByName = new LinkedHashMap<>();
        for (AgentKernelToolManifest tool : available.manifest()) {
            availableByName.put(tool.toolName(), tool);
        }
        List<AgentKernelToolManifest> restoredManifest = new ArrayList<>();
        Set<String> restoredWhitelist = new LinkedHashSet<>();
        for (ToolManifestSnapshot persisted : payload.tools()) {
            AgentKernelToolManifest live = availableByName.get(persisted.name());
            if (live == null
                    || !persisted.schemaSha256().equals(live.schemaSha256())
                    || persisted.readOnly() != live.readOnly()
                    || persisted.concurrencySafe() != live.concurrencySafe()
                    || !TOOL_WHITELIST_VERSION.equals(persisted.implementationVersion())) {
                throw new IllegalStateException(
                        "Persisted AgentScope tool is unavailable: " + persisted.name());
            }
            restoredManifest.add(live);
            restoredWhitelist.add(live.toolName());
        }
        AgentKernelKey key = AgentKernelKey.create(
                definitionKey,
                modelFingerprint,
                AgentKernelKey.promptVersion(
                        payload.systemPrompt(), payload.promptVariables()),
                restoredManifest,
                TOOL_WHITELIST_VERSION);
        return new AgentKernelSpec(
                key,
                model,
                definitionKey,
                payload.agentName(),
                payload.description(),
                payload.systemPrompt(),
                payload.promptVariables(),
                payload.maxIters(),
                restoredManifest,
                restoredWhitelist,
                TOOL_WHITELIST_VERSION,
                payload.outputSchema());
    }

    private AgentKernelSpec create(
            AiModel model,
            String definitionKey,
            String agentName,
            String description,
            String systemPrompt,
            Map<String, String> promptVariables,
            ToolSelection tools,
            String modelFingerprint,
            String outputSchema,
            Integer maxIters) {
        // 结构化交卷：schema 拼进提示词，之后 create 出来的 key / 快照都以这段为准
        // （更高能力的模型改走 response_format，见 AgentScopeHarnessFactory）
        String effectivePrompt = withOutputSchema(systemPrompt, outputSchema);
        String safePrompt = requireText(effectivePrompt, "systemPrompt");
        AgentKernelKey key = AgentKernelKey.create(
                definitionKey,
                modelFingerprint,
                AgentKernelKey.promptVersion(safePrompt, promptVariables),
                tools.manifest(),
                TOOL_WHITELIST_VERSION);
        return new AgentKernelSpec(
                key,
                model,
                definitionKey,
                agentName,
                description,
                safePrompt,
                promptVariables,
                maxIters != null && maxIters > 0
                        ? maxIters
                        : properties.getExecution().getMaxIters(),
                tools.manifest(),
                tools.whitelist(),
                TOOL_WHITELIST_VERSION,
                outputSchema);
    }

    /**
     * 有 schema 就在提示词末尾追加一段「只输出符合该 schema 的 JSON」。
     *
     * <p>这是 {@code prompt_only} 模型（默认档）的交卷方式；模型能力更高时
     * 由 {@code AgentScopeHarnessFactory} 改配 {@code response_format}，此时这里仍保留，
     * 作为「格式不被遵守」时的兜底提示。
     */
    private static String withOutputSchema(String systemPrompt, String outputSchema) {
        if (outputSchema == null || outputSchema.isBlank()) {
            return systemPrompt;
        }
        return systemPrompt
                + "\n\n## 输出格式（必须遵守）\n"
                + "完成任务后，只输出一个 JSON 对象，必须符合下面的 JSON Schema；"
                + "不要输出其它内容，也不要包在 Markdown 代码块里。\n"
                + outputSchema.trim();
    }

    private ToolSelection selectTools(
            String agentType,
            List<String> requestedTools,
            List<String> requestedMcpTools,
            Long ownerUserId) {
        Set<String> requested = requestedTools == null || requestedTools.isEmpty()
                ? null
                : Set.copyOf(requestedTools);
        Set<String> requestedMcp = requestedMcpTools == null
                ? null
                : Set.copyOf(requestedMcpTools);
        AiAgentDefinition definition = agentType == null ? null : agentService.getRequiredByType(agentType);
        if (definition != null && !Integer.valueOf(1).equals(definition.getEnableTools())) {
            if (requested != null || requestedMcp != null) {
                throw new IllegalArgumentException("Agent does not enable the requested tools");
            }
            return ToolSelection.empty();
        }
        List<AgentKernelToolManifest> manifest = new ArrayList<>();
        Set<String> whitelist = new LinkedHashSet<>();
        List<ToolExecutor> directTools = agentType == null
                ? toolConfigService.getEnabledTools()
                : toolConfigService.getEnabledToolsByAgent(agentType);
        for (ToolExecutor tool : directTools) {
            if (requested != null && !requested.contains(tool.getToolName())) {
                continue;
            }
            AgentScopeToolSchema.PreparedSchema schema = AgentScopeToolSchema.prepare(
                    objectMapper, tool.getParametersSchema(), tool.getToolName());
            add(manifest, whitelist, new AgentKernelToolManifest(
                    tool.getToolName(),
                    AgentKernelToolManifest.schemaSha256(schema.canonicalJson()),
                    tool.isReadOnly(),
                    tool.isConcurrencySafe()));
        }
        List<AiAgentDefinition.SubAgentToolDef> subAgents = agentType == null
                ? List.of()
                : toolConfigService.getSubAgentTools(agentType);
        for (AiAgentDefinition.SubAgentToolDef subAgent : subAgents) {
            if (requested != null && !requested.contains(subAgent.getToolName())) {
                continue;
            }
            AgentScopeToolSchema.PreparedSchema schema = AgentScopeToolSchema.prepareSubAgent(
                    objectMapper, subAgent.getParametersSchema(), subAgent.getToolName());
            add(manifest, whitelist, new AgentKernelToolManifest(
                    subAgent.getToolName(),
                    AgentKernelToolManifest.schemaSha256(schema.canonicalJson()),
                    false,
                    true));
        }
        if (requested != null && !whitelist.equals(requested)) {
            Set<String> unavailable = new LinkedHashSet<>(requested);
            unavailable.removeAll(whitelist);
            throw new IllegalArgumentException(
                    "Requested AgentScope tools are unavailable: " + unavailable);
        }
        String definitionKey = agentType == null ? DEFAULT_AGENT_KEY : agentType;
        List<AgentKernelToolManifest> availableMcpTools = ownerUserId == null
                ? mcpRegistry.manifestsForAgent(definitionKey)
                : mcpRegistry.manifestsForAgent(definitionKey, ownerUserId);
        if (requestedMcp != null) {
            Set<String> availableMcpNames = new LinkedHashSet<>();
            availableMcpTools.forEach(tool -> availableMcpNames.add(tool.toolName()));
            Set<String> unavailableMcp = new LinkedHashSet<>(requestedMcp);
            unavailableMcp.removeAll(availableMcpNames);
            if (!unavailableMcp.isEmpty()) {
                throw new IllegalArgumentException(
                        "Requested AgentScope MCP tools are unavailable: " + unavailableMcp);
            }
        }
        for (AgentKernelToolManifest mcpTool : availableMcpTools) {
            if (requestedMcp == null || requestedMcp.contains(mcpTool.toolName())) {
                add(manifest, whitelist, mcpTool);
            }
        }
        return new ToolSelection(manifest, whitelist);
    }

    private void add(
            List<AgentKernelToolManifest> manifest,
            Set<String> whitelist,
            AgentKernelToolManifest entry) {
        if (!whitelist.add(entry.toolName())) {
            throw new IllegalArgumentException("Duplicate AgentScope tool name: " + entry.toolName());
        }
        manifest.add(entry);
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public static Long ownerUserId(AgentKernelSpec spec) {
        return ownerUserId(spec.promptVariables());
    }

    private static Long ownerUserId(Map<String, String> promptVariables) {
        String value = promptVariables.get(OWNER_USER_ID_VARIABLE);
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException failure) {
            throw new IllegalArgumentException("Invalid AgentScope kernel owner user id", failure);
        }
    }

    private static String requireText(String value, String field) {
        String normalized = normalize(value);
        if (normalized == null) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return normalized;
    }

    private record ToolSelection(
            List<AgentKernelToolManifest> manifest,
            Set<String> whitelist) {
        private ToolSelection {
            manifest = List.copyOf(manifest);
            whitelist = Set.copyOf(whitelist);
        }

        private static ToolSelection empty() {
            return new ToolSelection(List.of(), Set.of());
        }
    }
}
