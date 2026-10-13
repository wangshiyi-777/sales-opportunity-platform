package com.company.sales.module.channel.service.contractadjustment;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.contractadjustment.vo.*;
import com.company.sales.module.channel.dal.dataobject.contractadjustment.ContractAdjustmentDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.contractadjustment.ContractAdjustmentMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 合同金额调整确认记录 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class ContractAdjustmentServiceImpl implements ContractAdjustmentService {

    @Resource
    private ContractAdjustmentMapper contractAdjustmentMapper;

    @Override
    public ContractAdjustmentDO getContractAdjustment(Long id) {
        return contractAdjustmentMapper.selectById(id);
    }

    @Override
    public PageResult<ContractAdjustmentDO> getContractAdjustmentPage(ContractAdjustmentPageReqVO pageReqVO) {
        return contractAdjustmentMapper.selectPage(pageReqVO);
    }

}
