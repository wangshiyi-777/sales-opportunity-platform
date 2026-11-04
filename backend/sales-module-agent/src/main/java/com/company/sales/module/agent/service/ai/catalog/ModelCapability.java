package com.company.sales.module.agent.service.ai.catalog;

import java.util.List;

/**
 * 模型能力快照（来自 models.dev 目录或内置兜底目录）。
 *
 * @param inputModalities  支持的输入模态，如 text、image、pdf
 * @param contextWindow    上下文窗口（token 数），未知为 null
 * @param supportReasoning 是否支持深度思考
 * @param reasoningEfforts 可选的思考等级，按目录给出的顺序
 * @param name             目录中的展示名称
 */
public record ModelCapability(
        List<String> inputModalities,
        Integer contextWindow,
        boolean supportReasoning,
        List<String> reasoningEfforts,
        String name) {
}
