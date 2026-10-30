package com.company.sales.module.agent.enums.ai;

/**
 * 模型的结构化输出能力档位。
 *
 * <p>决定「结构化交卷」怎么要求模型（见 {@code AgentScopeHarnessFactory}）：
 * <ul>
 *   <li>{@link #JSON_SCHEMA}：走 {@code response_format = json_schema}，最严格；</li>
 *   <li>{@link #JSON_OBJECT}：走 {@code response_format = json_object}，只保证是 JSON；</li>
 *   <li>{@link #PROMPT_ONLY}：不配 {@code response_format}，把 schema 写进提示词，服务端校验兜底。</li>
 * </ul>
 *
 * <p>默认 {@link #PROMPT_ONLY}：新模型不设也能用。可以在 AI 设置页用「测一下」自动探测。
 */
public enum StructuredOutputLevel {

    PROMPT_ONLY("prompt_only"),
    JSON_OBJECT("json_object"),
    JSON_SCHEMA("json_schema");

    private final String code;

    StructuredOutputLevel(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    /** 未知或空一律当 {@link #PROMPT_ONLY}，不抛异常（配置脏了不该让运行起不来）。 */
    public static StructuredOutputLevel parse(String code) {
        if (code == null || code.isBlank()) {
            return PROMPT_ONLY;
        }
        String normalized = code.trim().toLowerCase(java.util.Locale.ROOT);
        for (StructuredOutputLevel level : values()) {
            if (level.code.equals(normalized)) {
                return level;
            }
        }
        return PROMPT_ONLY;
    }
}
