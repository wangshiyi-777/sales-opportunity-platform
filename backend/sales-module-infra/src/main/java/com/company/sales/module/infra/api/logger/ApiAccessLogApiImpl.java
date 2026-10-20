package com.company.sales.module.infra.api.logger;

import com.company.sales.framework.common.biz.infra.logger.ApiAccessLogCommonApi;
import com.company.sales.framework.common.biz.infra.logger.dto.ApiAccessLogCreateReqDTO;
import com.company.sales.module.infra.service.logger.ApiAccessLogService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

/**
 * API 访问日志的 API 实现类
 *
 * @author 渠道商机管理平台
 */
@Service
@Validated
public class ApiAccessLogApiImpl implements ApiAccessLogCommonApi {

    @Resource
    private ApiAccessLogService apiAccessLogService;

    @Override
    public void createApiAccessLog(ApiAccessLogCreateReqDTO createDTO) {
        apiAccessLogService.createApiAccessLog(createDTO);
    }

}
