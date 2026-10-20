package com.company.sales.module.ai.framework.ai.core.webserch;

/**
 * 网络搜索客户端接口
 *
 * @author 渠道商机管理平台
 */
public interface AiWebSearchClient {

    /**
     * 网页搜索
     *
     * @param request 搜索请求
     * @return 搜索结果
     */
    AiWebSearchResponse search(AiWebSearchRequest request);

}
