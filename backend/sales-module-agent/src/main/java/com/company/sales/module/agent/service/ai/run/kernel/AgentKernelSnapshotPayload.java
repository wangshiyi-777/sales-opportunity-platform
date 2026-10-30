package com.company.sales.module.agent.service.ai.run.kernel;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.company.sales.module.agent.service.ai.agentscope.kernel.AgentPromptVariables;

/**
 * 内核快照载荷。
 *
 * <p>{@code outputSchema} 是后加的**可选**字段，放在最后并配合 {@code NON_NULL}：
 * 旧运行（没有这个字段）重建出来的规范化 JSON 与原来**逐字节一致**，
 * 所以不需要升 {@code schemaVersion}，也不会卡住重启恢复。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AgentKernelSnapshotPayload(
        int schemaVersion,
        String agentDefinitionStableKey,
        String agentName,
        String description,
        String systemPrompt,
        Map<String, String> promptVariables,
        int maxIters,
        String modelConfigId,
        long modelConfigVersion,
        String provider,
        String modelCode,
        JsonNode modelOptions,
        List<ToolManifestSnapshot> tools,
        String applicationVersion,
        String outputSchema) {

    public static final int CURRENT_SCHEMA_VERSION = 2;

    public AgentKernelSnapshotPayload {
        if (schemaVersion != CURRENT_SCHEMA_VERSION) {
            throw new IllegalArgumentException("schemaVersion must be 2");
        }
        agentDefinitionStableKey = ToolManifestSnapshot.requireText(
                agentDefinitionStableKey, "agentDefinitionStableKey");
        agentName = ToolManifestSnapshot.requireText(agentName, "agentName");
        description = ToolManifestSnapshot.requireText(description, "description");
        systemPrompt = ToolManifestSnapshot.requireText(systemPrompt, "systemPrompt");
        promptVariables = AgentPromptVariables.immutable(promptVariables);
        if (maxIters <= 0) {
            throw new IllegalArgumentException("maxIters must be greater than zero");
        }
        modelConfigId = ToolManifestSnapshot.requireText(modelConfigId, "modelConfigId");
        if (modelConfigVersion <= 0) {
            throw new IllegalArgumentException("modelConfigVersion must be positive");
        }
        provider = ToolManifestSnapshot.requireText(provider, "provider");
        modelCode = ToolManifestSnapshot.requireText(modelCode, "modelCode");
        modelOptions = Objects.requireNonNull(modelOptions, "modelOptions must not be null")
                .deepCopy();
        if (!modelOptions.isObject()) {
            throw new IllegalArgumentException("modelOptions must be a JSON object");
        }
        tools = List.copyOf(Objects.requireNonNull(tools, "tools must not be null"));
        Set<String> names = new HashSet<>();
        for (ToolManifestSnapshot tool : tools) {
            Objects.requireNonNull(tool, "tools entry must not be null");
            if (!names.add(tool.name())) {
                throw new IllegalArgumentException("duplicate tool snapshot: " + tool.name());
            }
        }
        applicationVersion = ToolManifestSnapshot.requireText(
                applicationVersion, "applicationVersion");
        if (outputSchema != null && outputSchema.isBlank()) {
            throw new IllegalArgumentException("outputSchema must not be blank when present");
        }
    }

    public AgentKernelSnapshotPayload(
            int schemaVersion,
            String agentDefinitionStableKey,
            String agentName,
            String description,
            String systemPrompt,
            int maxIters,
            String modelConfigId,
            long modelConfigVersion,
            String provider,
            String modelCode,
            JsonNode modelOptions,
            List<ToolManifestSnapshot> tools,
            String applicationVersion) {
        this(schemaVersion, agentDefinitionStableKey, agentName, description, systemPrompt,
                Map.of(), maxIters, modelConfigId, modelConfigVersion, provider, modelCode,
                modelOptions, tools, applicationVersion, null);
    }

    @Override
    public JsonNode modelOptions() {
        return modelOptions.deepCopy();
    }
}
