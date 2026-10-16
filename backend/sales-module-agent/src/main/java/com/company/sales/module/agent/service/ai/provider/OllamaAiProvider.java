package com.company.sales.module.agent.service.ai.provider;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.agent.controller.ai.vo.RemoteModelVO;
import com.company.sales.module.agent.service.ai.proxy.AiProxySupport;
import io.agentscope.core.model.ChatModelBase;
import io.agentscope.core.model.transport.HttpTransport;
import io.agentscope.extensions.model.ollama.OllamaChatModel;
import io.agentscope.extensions.model.ollama.options.OllamaOptions;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * Ollama 提供商。
 */
@Component
@Slf4j
public class OllamaAiProvider extends AbstractAiProvider {

    @Override
    public boolean supports(String platform) {
        return platform != null && "ollama".equalsIgnoreCase(platform);
    }

    @Override
    public ChatModelBase createAgentScopeModel(AiProviderContext context) {
        String baseUrl = normalizeBaseUrl(context.getBaseUrl());
        if (StrUtil.isBlank(baseUrl)) {
            baseUrl = "http://localhost:11434";
        }
        OllamaChatModel.Builder builder = OllamaChatModel.builder()
                .modelName(context.getModelName())
                .baseUrl(baseUrl);
        Double temperature = getConfigDouble(context.getConfig(), "temperature");
        Double topP = getConfigDouble(context.getConfig(), "topP", "top_p");
        if (temperature != null || topP != null) {
            OllamaOptions.Builder options = OllamaOptions.builder();
            if (temperature != null) {
                options.temperature(temperature);
            }
            if (topP != null) {
                options.topP(topP);
            }
            builder.defaultOptions(options.build());
        }
        HttpTransport proxyTransport = AiProxySupport.agentScopeHttpTransport(context.getApiConfig());
        if (proxyTransport != null) {
            builder.httpTransport(proxyTransport);
        }
        return builder.build();
    }

    @Override
    public List<RemoteModelVO> listRemoteModels(AiProviderContext context) {
        String baseUrl = normalizeBaseUrl(context.getBaseUrl());
        if (StrUtil.isBlank(baseUrl)) {
            baseUrl = "http://localhost:11434";
        }
        String url = baseUrl + "/api/tags";
        log.info("[OllamaAiProvider] 获取远程模型列表: {}", url);
        String response = executeGet(url, java.util.Map.of(), context.getApiConfig());
        return parseOllamaTags(response);
    }
}
