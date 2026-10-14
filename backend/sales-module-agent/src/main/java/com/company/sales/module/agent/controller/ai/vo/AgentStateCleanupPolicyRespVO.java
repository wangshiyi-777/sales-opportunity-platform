package com.company.sales.module.agent.controller.ai.vo;

import java.time.Instant;

public record AgentStateCleanupPolicyRespVO(
        int cleanupIntervalDays,
        int retentionDays,
        Instant nextCleanupAt,
        Instant lastCleanupAt) {
}
