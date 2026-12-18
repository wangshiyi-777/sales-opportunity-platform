package com.company.sales.module.agent.service.ai.agentscope;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.agent.common.BusinessException;
import com.company.sales.module.agent.config.AgentModelProperties;
import com.company.sales.module.agent.entity.ai.AiModel;
import com.company.sales.module.agent.service.ai.AiModelService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * 选模器：决定一次运行用哪个对话模型。
 *
 * <p>顺序（只在不带 {@code modelId} 时才有得选）：
 * <ol>
 *   <li>请求里显式给了 {@code modelId} → 沿用原来的校验（存在 + 启用）；</li>
 *   <li>没给 → 看 {@code app.agent.models.codes} 里这个 agentType 有没有配模型标识，
 *       配了就按标识取第一条启用的文本对话模型；</li>
 *   <li>没配或配的标识查不到 → 回退后台默认对话模型（没有就报「未配置默认对话模型」）。</li>
 * </ol>
 *
 * <p>这样「哪个助手走哪个协议」完全由模型记录自己决定（OpenAI 兼容 / Anthropic / 其它），
 * 代码里不写死任何模型名或厂商。
 */
@Slf4j
@Component
public class AgentModelSelector {

    private final AiModelService modelService;
    private final AgentModelProperties properties;

    public AgentModelSelector(AiModelService modelService, AgentModelProperties properties) {
        this.modelService = Objects.requireNonNull(modelService, "modelService must not be null");
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
    }

    /**
     * 解析本次运行要用的对话模型。
     *
     * @param agentType   智能体类型（{@code AiAgentDefinition.type()}），用于查配置里的模型标识
     * @param requestedId 请求显式指定的模型 ID，可为 null
     * @return 可用的对话模型（一定存在且已启用）
     */
    public AiModel resolve(String agentType, Long requestedId) {
        if (requestedId != null) {
            AiModel model = modelService.getById(requestedId);
            if (model == null) {
                throw new BusinessException("AI 模型不存在: " + requestedId);
            }
            if (!Integer.valueOf(1).equals(model.getStatus())) {
                throw new BusinessException("AI 模型未启用: " + model.getId());
            }
            return model;
        }
        String code = configuredCode(agentType);
        if (code != null) {
            AiModel byCode = modelService.getEnabledChatByCode(code);
            if (byCode != null) {
                return byCode;
            }
            log.warn("[AgentModelSelector] agentType={} 配置的模型标识 {} 没有可用的文本对话模型，回退默认模型",
                    agentType, code);
        }
        AiModel fallback = modelService.getDefaultByType(1);
        if (fallback == null || !Integer.valueOf(1).equals(fallback.getStatus())) {
            throw new BusinessException("未配置默认对话模型");
        }
        return fallback;
    }

    private String configuredCode(String agentType) {
        if (StrUtil.isBlank(agentType)) {
            return null;
        }
        String code = properties.getCodes().get(agentType);
        return StrUtil.isBlank(code) ? null : code.trim();
    }
}
