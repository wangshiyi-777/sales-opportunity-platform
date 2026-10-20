package com.company.sales.module.system.api.logger;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.framework.common.biz.system.logger.dto.OperateLogCreateReqDTO;
import com.company.sales.module.system.api.logger.dto.OperateLogPageReqDTO;
import com.company.sales.module.system.api.logger.dto.OperateLogRespDTO;
import com.company.sales.module.system.dal.dataobject.logger.OperateLogDO;
import com.company.sales.module.system.service.logger.OperateLogService;
import org.dromara.core.trans.anno.TransMethodResult;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

/**
 * 操作日志 API 实现类
 *
 * @author 渠道商机管理平台
 */
@Service
@Validated
public class OperateLogApiImpl implements OperateLogApi {

    @Resource
    private OperateLogService operateLogService;

    @Override
    public void createOperateLog(OperateLogCreateReqDTO createReqDTO) {
        operateLogService.createOperateLog(createReqDTO);
    }

    @Override
    @TransMethodResult
    public PageResult<OperateLogRespDTO> getOperateLogPage(OperateLogPageReqDTO pageReqDTO) {
        PageResult<OperateLogDO> operateLogPage = operateLogService.getOperateLogPage(pageReqDTO);
        return BeanUtils.toBean(operateLogPage, OperateLogRespDTO.class);
    }

}
