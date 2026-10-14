package com.company.sales.module.agent.controller.ai.vo;

import com.company.sales.module.agent.entity.ai.AgentWorkspaceMigration;

public record AgentWorkspaceConfigRespVO(
        String backendType,
        Long storageConfigId,
        String localPath,
        String migrationStatus,
        Long activeMigrationId,
        long entryCount,
        long contentBytes,
        AgentWorkspaceMigration latestMigration) {
}
