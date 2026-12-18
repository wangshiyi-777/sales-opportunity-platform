package com.company.sales.module.agent.service.ai.agentscope;

import com.company.sales.module.agent.common.BusinessException;
import com.company.sales.module.agent.config.AgentModelProperties;
import com.company.sales.module.agent.entity.ai.AiModel;
import com.company.sales.module.agent.service.ai.AiModelService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 选模器断言：显式 modelId 优先并沿用原校验，其次按 agentType 绑定的模型标识取启用模型，
 * 都没有时回退默认对话模型；代码里不写死任何模型名或厂商。
 */
class AgentModelSelectorTest {

    private static AiModel model(Long id, Integer status) {
        AiModel model = new AiModel();
        model.setId(id);
        model.setStatus(status);
        return model;
    }

    private static AgentModelProperties props(Map<String, String> codes) {
        AgentModelProperties properties = new AgentModelProperties();
        properties.setCodes(new HashMap<>(codes));
        return properties;
    }

    @Test
    void explicitModelIdWinsAndSkipsConfiguredCode() {
        AiModelService modelService = Mockito.mock(AiModelService.class);
        AiModel explicit = model(7L, 1);
        when(modelService.getById(7L)).thenReturn(explicit);
        AgentModelSelector selector = new AgentModelSelector(
                modelService, props(Map.of("channel_assistant", "claude-sonnet")));

        assertSame(explicit, selector.resolve("channel_assistant", 7L));
        verify(modelService, never()).getEnabledChatByCode(anyString());
        verify(modelService, never()).getDefaultByType(any());
    }

    @Test
    void explicitModelIdStillValidatedForExistenceAndStatus() {
        AiModelService modelService = Mockito.mock(AiModelService.class);
        when(modelService.getById(7L)).thenReturn(null);
        AgentModelSelector selector = new AgentModelSelector(modelService, props(Map.of()));

        BusinessException missing = assertThrows(BusinessException.class,
                () -> selector.resolve("channel_assistant", 7L));
        assertTrue(missing.getMessage().contains("不存在"), missing.getMessage());

        AiModel disabled = model(8L, 0);
        when(modelService.getById(8L)).thenReturn(disabled);
        BusinessException notEnabled = assertThrows(BusinessException.class,
                () -> selector.resolve("channel_assistant", 8L));
        assertTrue(notEnabled.getMessage().contains("未启用"), notEnabled.getMessage());
    }

    @Test
    void configuredCodeIsUsedWhenNoExplicitModel() {
        AiModelService modelService = Mockito.mock(AiModelService.class);
        AiModel byCode = model(11L, 1);
        when(modelService.getEnabledChatByCode("claude-sonnet")).thenReturn(byCode);
        AgentModelSelector selector = new AgentModelSelector(
                modelService, props(Map.of("channel_assistant_genui", " claude-sonnet ")));

        assertSame(byCode, selector.resolve("channel_assistant_genui", null));
        verify(modelService, never()).getDefaultByType(any());
    }

    @Test
    void missingOrBlankCodeFallsBackToDefault() {
        AiModelService modelService = Mockito.mock(AiModelService.class);
        AiModel fallback = model(3L, 1);
        when(modelService.getDefaultByType(1)).thenReturn(fallback);
        AgentModelSelector selector = new AgentModelSelector(
                modelService, props(Map.of("channel_assistant", "   ")));

        assertSame(fallback, selector.resolve("channel_assistant", null),
                "空白模型标识视为未配置，必须回退默认对话模型");
        verify(modelService, never()).getEnabledChatByCode(anyString());
    }

    @Test
    void unknownAgentTypeFallsBackToDefault() {
        AiModelService modelService = Mockito.mock(AiModelService.class);
        AiModel fallback = model(3L, 1);
        when(modelService.getDefaultByType(1)).thenReturn(fallback);
        AgentModelSelector selector = new AgentModelSelector(modelService, props(Map.of()));

        assertSame(fallback, selector.resolve("some_other_agent", null));
        assertSame(fallback, selector.resolve(null, null));
    }

    @Test
    void configuredCodeWithoutEnabledModelFallsBackToDefault() {
        AiModelService modelService = Mockito.mock(AiModelService.class);
        when(modelService.getEnabledChatByCode("claude-sonnet")).thenReturn(null);
        AiModel fallback = model(3L, 1);
        when(modelService.getDefaultByType(1)).thenReturn(fallback);
        AgentModelSelector selector = new AgentModelSelector(
                modelService, props(Map.of("channel_assistant", "claude-sonnet")));

        assertSame(fallback, selector.resolve("channel_assistant", null));
    }

    @Test
    void noDefaultModelRaisesReadableError() {
        AiModelService modelService = Mockito.mock(AiModelService.class);
        when(modelService.getDefaultByType(1)).thenReturn(null);
        AgentModelSelector selector = new AgentModelSelector(modelService, props(Map.of()));

        BusinessException error = assertThrows(BusinessException.class,
                () -> selector.resolve("channel_assistant", null));
        assertTrue(error.getMessage().contains("未配置默认对话模型"), error.getMessage());
    }
}
