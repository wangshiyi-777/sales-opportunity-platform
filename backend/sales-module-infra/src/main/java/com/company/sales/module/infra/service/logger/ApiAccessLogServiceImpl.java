package com.company.sales.module.infra.service.logger;

import com.company.sales.framework.common.biz.infra.logger.dto.ApiAccessLogCreateReqDTO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.framework.common.util.string.StrUtils;
import com.company.sales.framework.tenant.core.context.TenantContextHolder;
import com.company.sales.framework.tenant.core.util.TenantUtils;
import com.company.sales.module.infra.controller.admin.logger.vo.apiaccesslog.ApiAccessLogPageReqVO;
import com.company.sales.module.infra.dal.dataobject.logger.ApiAccessLogDO;
import com.company.sales.module.infra.dal.mysql.logger.ApiAccessLogMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;

import static com.company.sales.module.infra.dal.dataobject.logger.ApiAccessLogDO.REQUEST_PARAMS_MAX_LENGTH;
import static com.company.sales.module.infra.dal.dataobject.logger.ApiAccessLogDO.RESULT_MSG_MAX_LENGTH;

/**
 * API 访问日志 Service 实现类
 *
 * @author 渠道商机管理平台
 */
@Slf4j
@Service
@Validated
public class ApiAccessLogServiceImpl implements ApiAccessLogService {

    @Resource
    private ApiAccessLogMapper apiAccessLogMapper;

    @Override
    public void createApiAccessLog(ApiAccessLogCreateReqDTO createDTO) {
        ApiAccessLogDO apiAccessLog = BeanUtils.toBean(createDTO, ApiAccessLogDO.class);
        apiAccessLog.setRequestParams(StrUtils.maxLength(apiAccessLog.getRequestParams(), REQUEST_PARAMS_MAX_LENGTH));
        apiAccessLog.setResultMsg(StrUtils.maxLength(apiAccessLog.getResultMsg(), RESULT_MSG_MAX_LENGTH));
        // 下面这几个都是 varchar，注解里写的操作名一长就超（如「删除渠道商机（cascade=true 时连带删除…）」），
        // 插入直接报 Data too long。写日志绝不能影响业务，这里统一按列宽截断。
        apiAccessLog.setOperateModule(StrUtils.maxLength(apiAccessLog.getOperateModule(), 50));
        apiAccessLog.setOperateName(StrUtils.maxLength(apiAccessLog.getOperateName(), 50));
        apiAccessLog.setApplicationName(StrUtils.maxLength(apiAccessLog.getApplicationName(), 50));
        apiAccessLog.setUserIp(StrUtils.maxLength(apiAccessLog.getUserIp(), 50));
        apiAccessLog.setUserAgent(StrUtils.maxLength(apiAccessLog.getUserAgent(), 512));
        apiAccessLog.setRequestUrl(StrUtils.maxLength(apiAccessLog.getRequestUrl(), 255));
        if (TenantContextHolder.getTenantId() != null) {
            apiAccessLogMapper.insert(apiAccessLog);
        } else {
            // 极端情况下，上下文中没有租户时，此时忽略租户上下文，避免插入失败！
            TenantUtils.executeIgnore(() -> apiAccessLogMapper.insert(apiAccessLog));
        }
    }

    @Override
    public ApiAccessLogDO getApiAccessLog(Long id) {
        return apiAccessLogMapper.selectById(id);
    }

    @Override
    public PageResult<ApiAccessLogDO> getApiAccessLogPage(ApiAccessLogPageReqVO pageReqVO) {
        return apiAccessLogMapper.selectPage(pageReqVO);
    }

    @Override
    @SuppressWarnings("DuplicatedCode")
    public Integer cleanAccessLog(Integer exceedDay, Integer deleteLimit) {
        int count = 0;
        LocalDateTime expireDate = LocalDateTime.now().minusDays(exceedDay);
        // 循环删除，直到没有满足条件的数据
        for (int i = 0; i < Short.MAX_VALUE; i++) {
            int deleteCount = apiAccessLogMapper.deleteByCreateTimeLt(expireDate, deleteLimit);
            count += deleteCount;
            // 达到删除预期条数，说明到底了
            if (deleteCount < deleteLimit) {
                break;
            }
        }
        return count;
    }

}
