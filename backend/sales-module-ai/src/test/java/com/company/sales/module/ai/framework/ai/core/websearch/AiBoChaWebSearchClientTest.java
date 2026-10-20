package com.company.sales.module.ai.framework.ai.core.websearch;

import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.ai.framework.ai.core.webserch.AiWebSearchRequest;
import com.company.sales.module.ai.framework.ai.core.webserch.AiWebSearchResponse;
import com.company.sales.module.ai.framework.ai.core.webserch.bocha.AiBoChaWebSearchClient;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/**
 * {@link AiBoChaWebSearchClient} 集成测试类
 *
 * @author 渠道商机管理平台
 */
public class AiBoChaWebSearchClientTest {

    private final AiBoChaWebSearchClient webSearchClient = new AiBoChaWebSearchClient(
            "sk-test-placeholder");

    @Test
    @Disabled
    public void testSearch() {
        AiWebSearchRequest request = new AiWebSearchRequest()
                .setQuery("阿里巴巴")
                .setCount(3);
        AiWebSearchResponse response = webSearchClient.search(request);
        System.out.println(JsonUtils.toJsonPrettyString(response));
    }

}