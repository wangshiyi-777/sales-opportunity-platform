package com.company.sales.module.agent.config.ai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Generative UI 双提示词隔离断言：可视化版必须与普通版共用同一套工具白名单，
 * 系统提示词在基础提示词之后追加 {@code channel-assistant.genui.md}，两条提示词互不污染。
 */
class ChannelAssistantGenuiPromptTest {

    private final AiAgentRegistry registry = new AiAgentRegistry();

    @Test
    void genuiAgentReusesChannelToolsAndAppendsGenuiPrompt() {
        AiAgentDefinition plain = registry.getByType("channel_assistant");
        AiAgentDefinition genui = registry.getByType("channel_assistant_genui");

        assertNotNull(plain, "普通版渠道经营助手必须已注册");
        assertNotNull(genui, "可视化版渠道经营助手必须已注册");
        assertEquals(plain.getToolNames(), genui.getToolNames(), "两个版本必须共用同一套工具白名单");
        assertEquals(Integer.valueOf(1), genui.getEnableTools(), "可视化版仍需启用工具");
        assertNull(genui.getOutputSchema(), "对话助手不能配结构化交卷 schema");
        assertNotEquals(plain.getName(), genui.getName(), "两个版本名称必须可区分");

        String plainPrompt = plain.getSystemPrompt();
        String genuiPrompt = genui.getSystemPrompt();

        assertNotNull(plainPrompt);
        assertNotNull(genuiPrompt);
        assertTrue(genuiPrompt.startsWith(plainPrompt), "可视化版提示词必须以基础提示词开头");
        assertTrue(genuiPrompt.length() > plainPrompt.length(), "可视化版必须多出可视化块约定");
        assertTrue(genuiPrompt.contains("root = Stack("), "必须带上 OpenUI Lang 根节点约定");
        assertTrue(genuiPrompt.contains("yuan"), "必须带上金额单位约定");
        assertFalse(plainPrompt.contains("root = Stack("), "普通版提示词不得混入可视化块约定");
        assertFalse(plainPrompt.contains("Card(children"), "普通版提示词不得混入组件签名");
    }

    @Test
    void plainAgentTypeStillPointsAtBasePromptOnly() {
        AiAgentDefinition plain = registry.getByType("channel_assistant");

        assertNotNull(plain);
        assertEquals("channel_assistant", plain.getType());
        assertTrue(plain.getSystemPrompt().contains("query_pipeline"), "基础提示词仍要说明只读工具");
        assertTrue(plain.getSystemPrompt().contains("register_invoice"), "基础提示词仍要说明写操作工具");
    }
}
