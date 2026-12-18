package com.company.sales.module.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 按智能体类型绑定对话模型的配置。
 *
 * <p>不带 {@code modelId} 发起运行时的选模顺序：
 * <ol>
 *   <li>{@link #codes} 里按 {@code agentType} 配了模型标识 → 取该标识下第一条启用的文本对话模型；</li>
 *   <li>没配或查不到 → 回退到后台的默认对话模型。</li>
 * </ol>
 *
 * <p>配置里只放「模型标识」（{@code afv_ai_model.code}），具体走哪个协议、哪个 API 配置由模型记录本身决定，
 * 所以同一套配置既能指向 OpenAI 兼容模型，也能指向 Anthropic 模型，代码里不硬编码任何模型名。
 *
 * <pre>
 * app:
 *   agent:
 *     models:
 *       codes:
 *         channel_assistant: ${CHANNEL_ASSISTANT_MODEL_CODE:}
 *         channel_assistant_genui: ${CHANNEL_ASSISTANT_MODEL_CODE:}
 * </pre>
 */
@ConfigurationProperties(prefix = "app.agent.models")
public class AgentModelProperties {

    /** agentType → 模型标识（afv_ai_model.code）；值为空白视为未配置。 */
    private Map<String, String> codes = new LinkedHashMap<>();

    public Map<String, String> getCodes() {
        return codes;
    }

    public void setCodes(Map<String, String> codes) {
        this.codes = codes == null ? new LinkedHashMap<>() : new LinkedHashMap<>(codes);
    }
}
