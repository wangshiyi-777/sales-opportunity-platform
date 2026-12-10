package com.company.sales.module.agent.service.ai.provider;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.agent.controller.ai.vo.RemoteModelVO;
import com.company.sales.module.agent.entity.ai.ApiConfig;
import com.company.sales.module.agent.service.ai.proxy.AiProxySupport;
import io.agentscope.core.model.ChatModelBase;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.transport.HttpTransport;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * OpenAI 兼容提供商。
 */
@Component
@Slf4j
public class OpenAiCompatibleAiProvider extends AbstractAiProvider {

    private static final Set<String> SUPPORTED_PLATFORMS = Set.of(
            "openai_compatible", "openai", "deepseek", "zhipu", "moonshot", "volcengine", "siliconflow", "newapi");

    @Override
    public boolean supports(String platform) {
        return platform != null && SUPPORTED_PLATFORMS.contains(platform.toLowerCase());
    }

    @Override
    public ChatModelBase createAgentScopeModel(AiProviderContext context) {
        String platform = context.getPlatform();
        String apiKey = context.getApiKey();
        String baseUrl = resolveRootBaseUrl(platform, context.getBaseUrl());
        String endpointPath = resolveCompletionsPath(context);

        requireApiKey(apiKey, "OpenAI Compatible (" + platform + ")");

        GenerateOptions generateOptions = buildGenerateOptions(context);
        OpenAIChatModel.Builder builder = OpenAIChatModel.builder()
                .apiKey(apiKey)
                .modelName(context.getModelName())
                .stream(true);
        if (generateOptions != null) {
            builder.generateOptions(generateOptions);
        }
        if (StrUtil.isNotBlank(baseUrl)) {
            builder.baseUrl(baseUrl);
        }
        builder.endpointPath(endpointPath);
        HttpTransport proxyTransport = AiProxySupport.agentScopeHttpTransport(context.getApiConfig());
        if (proxyTransport != null) {
            builder.httpTransport(proxyTransport);
        }
        return builder.build();
    }

    @Override
    public List<RemoteModelVO> listRemoteModels(AiProviderContext context) {
        String rootBaseUrl = resolveRootBaseUrl(context.getPlatform(), context.getBaseUrl());
        String url = joinUrl(rootBaseUrl, resolveModelsPath(context));

        log.info("[OpenAiCompatibleAiProvider] 获取远程模型列表: {}", url);
        String response = executeGet(url, context.getApiKey() == null
                ? Map.of()
            : Map.of("Authorization", "Bearer " + context.getApiKey()), context.getApiConfig());
        return parseDataArrayModels(response, context.getPlatform());
    }

    private GenerateOptions buildGenerateOptions(AiProviderContext context) {
        GenerateOptions.Builder builder = GenerateOptions.builder();
        boolean hasOptions = false;

        Double temperature = getConfigDoubleValue(context.getConfig(), "temperature");
        if (temperature != null) {
            builder.temperature(temperature);
            hasOptions = true;
        }

        Double topP = getConfigDoubleValue(context.getConfig(), "topP", "top_p");
        if (topP != null) {
            builder.topP(topP);
            hasOptions = true;
        }

        Integer maxTokens = getConfigInteger(context.getConfig(), "maxTokens", "max_tokens");
        if (maxTokens != null) {
            builder.maxTokens(maxTokens);
            builder.maxCompletionTokens(maxTokens);
            hasOptions = true;
        }

        String reasoningEffort = getConfigString(context.getConfig(), "reasoningEffort", "reasoning_effort");
        if (StrUtil.isNotBlank(reasoningEffort)) {
            builder.reasoningEffort(reasoningEffort);
            hasOptions = true;
        }

        Integer thinkingBudget = getConfigInteger(context.getConfig(), "thinkingBudget", "thinking_budget");
        if (thinkingBudget != null) {
            builder.thinkingBudget(thinkingBudget);
            hasOptions = true;
        }

        // 五期修复：`include_reasoning` 只有部分供应商接受，很多会直接返回 422
        // （extra_forbidden）。原来「模型标注支持推理就当它接受」，一旦标注不准，
        // 整个对话和拆单链路全部 422——实测已踩过两次（DeepSeek-V4.1、GLM 5.3）。
        // 现在改成：只有模型配置里**显式**写了 includeReasoning 才发送，绝不靠标注推断。
        Boolean includeReasoning = getConfigBoolean(context.getConfig(), "includeReasoning", "include_reasoning");
        if (Boolean.TRUE.equals(includeReasoning)) {
            builder.additionalBodyParam("include_reasoning", Boolean.TRUE);
            hasOptions = true;
        }

        return hasOptions ? builder.build() : null;
    }

    private Double getConfigDoubleValue(Map<String, Object> config, String... keys) {
        Object value = getConfigValue(config, keys);
        if (value == null) {
            return null;
        }
        try {
            return toDouble(value);
        } catch (Exception e) {
            log.warn("[OpenAiCompatibleAiProvider] 参数解析失败: keys={}, value={}", String.join(",", keys), value);
            return null;
        }
    }

    private String resolveCompletionsPath(AiProviderContext context) {
        return switch (context.getPlatform().toLowerCase()) {
            case "zhipu" -> "/api/paas/v4/chat/completions";
            case "volcengine" -> "/api/v3/chat/completions";
            default -> shouldAutoAppendV1Path(context) ? "/v1/chat/completions" : "/chat/completions";
        };
    }

    private String resolveModelsPath(AiProviderContext context) {
        return switch (context.getPlatform().toLowerCase()) {
            case "zhipu" -> "/api/paas/v4/models";
            case "volcengine" -> "/api/v3/models";
            default -> shouldAutoAppendV1Path(context) ? "/v1/models" : "/models";
        };
    }

    private String resolveRootBaseUrl(String platform, String baseUrl) {
        return StrUtil.isBlank(baseUrl) ? inferRootBaseUrl(platform) : normalizeBaseUrl(baseUrl);
    }

    private boolean shouldAutoAppendV1Path(AiProviderContext context) {
        if (!"openai_compatible".equalsIgnoreCase(context.getPlatform())) {
            return true;
        }
        ApiConfig apiConfig = context.getApiConfig();
        return apiConfig == null || !Boolean.FALSE.equals(apiConfig.getAutoAppendV1Path());
    }

    private String inferRootBaseUrl(String platform) {
        return switch (platform.toLowerCase()) {
            case "deepseek" -> "https://api.deepseek.com";
            case "zhipu" -> "https://open.bigmodel.cn";
            case "volcengine" -> "https://ark.cn-beijing.volces.com";
            case "moonshot" -> "https://api.moonshot.cn";
            case "siliconflow" -> "https://api.siliconflow.cn";
            case "newapi" -> "https://docs.newapi.ai";
            case "openai" -> "https://api.openai.com";
            default -> "https://api.openai.com";
        };
    }
}
