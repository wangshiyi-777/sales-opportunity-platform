package com.company.sales.module.infra.framework.web.config;

import com.company.sales.framework.swagger.config.SalesSwaggerAutoConfiguration;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * infra 模块的 web 组件的 Configuration
 *
 * @author 渠道商机管理平台
 */
@Configuration(proxyBeanMethods = false)
public class InfraWebConfiguration {

    /**
     * infra 模块的 API 分组
     */
    @Bean
    public GroupedOpenApi infraGroupedOpenApi() {
        return SalesSwaggerAutoConfiguration.buildGroupedOpenApi("infra");
    }

}
