package com.company.sales.module.system.framework.web.config;

import com.company.sales.framework.swagger.config.SalesSwaggerAutoConfiguration;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * system 模块的 web 组件的 Configuration
 *
 * @author 渠道商机管理平台
 */
@Configuration(proxyBeanMethods = false)
public class SystemWebConfiguration {

    /**
     * system 模块的 API 分组
     */
    @Bean
    public GroupedOpenApi systemGroupedOpenApi() {
        return SalesSwaggerAutoConfiguration.buildGroupedOpenApi("system");
    }

}
