package com.company.sales.module.agent.service.ai.model;

/**
 * AI 模型显式元数据。
 */
public record AiModelMetadata(
        String platform,
        String normalizedPlatform,
        String modelProtocol
) {
}
