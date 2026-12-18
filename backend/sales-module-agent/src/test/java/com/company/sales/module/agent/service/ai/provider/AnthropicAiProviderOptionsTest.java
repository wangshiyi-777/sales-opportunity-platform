package com.company.sales.module.agent.service.ai.provider;

import io.agentscope.core.model.GenerateOptions;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Anthropic 生成参数断言：模型配置里的 maxTokens / max_tokens 必须映射到
 * {@link GenerateOptions#getMaxTokens()}，否则 Claude 调用会因缺省输出上限被截断。
 *
 * <p>被测方法为私有，单测用反射直接调用，不发起任何网络请求。
 */
class AnthropicAiProviderOptionsTest {

    private final AnthropicAiProvider provider = new AnthropicAiProvider();

    private GenerateOptions options(Map<String, Object> config) throws Exception {
        Method method = AnthropicAiProvider.class.getDeclaredMethod("buildReasoningOptions", AiProviderContext.class);
        method.setAccessible(true);
        AiProviderContext context = AiProviderContext.builder().config(config).build();
        return (GenerateOptions) method.invoke(provider, context);
    }

    @Test
    void maxTokensCamelCaseMapsToGenerateOptions() throws Exception {
        GenerateOptions result = options(Map.of("maxTokens", 4096));

        assertNotNull(result, "配了 maxTokens 就必须产出 GenerateOptions");
        assertEquals(Integer.valueOf(4096), result.getMaxTokens());
    }

    @Test
    void maxTokensSnakeCaseAlsoAccepted() throws Exception {
        GenerateOptions result = options(Map.of("max_tokens", 8192));

        assertNotNull(result);
        assertEquals(Integer.valueOf(8192), result.getMaxTokens());
    }

    @Test
    void numericStringIsParsed() throws Exception {
        GenerateOptions result = options(Map.of("maxTokens", "2048"));

        assertNotNull(result);
        assertEquals(Integer.valueOf(2048), result.getMaxTokens());
    }

    @Test
    void noConfigProducesNoOptions() throws Exception {
        assertNull(options(Map.of()), "没配任何参数时不应产出 GenerateOptions");
    }

    @Test
    void maxTokensCombinesWithThinkingBudget() throws Exception {
        GenerateOptions result = options(Map.of("maxTokens", 4096, "thinkingBudget", 2048));

        assertNotNull(result);
        assertEquals(Integer.valueOf(4096), result.getMaxTokens());
        assertEquals(Integer.valueOf(2048), result.getThinkingBudget());
        assertEquals(Map.of("type", "enabled", "budget_tokens", 2048),
                result.getAdditionalBodyParams().get("thinking"));
    }
}
