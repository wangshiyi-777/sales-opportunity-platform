package com.company.sales.module.channel.service.contractrelation;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.contractrelation.vo.*;
import com.company.sales.module.channel.dal.dataobject.contractrelation.ContractRelationDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.contractrelation.ContractRelationMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 上游合同与本方合同对应关系 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class ContractRelationServiceImpl implements ContractRelationService {

    @Resource
    private ContractRelationMapper contractRelationMapper;

    @Override
    public ContractRelationDO getContractRelation(Long id) {
        return contractRelationMapper.selectById(id);
    }

    @Override
    public PageResult<ContractRelationDO> getContractRelationPage(ContractRelationPageReqVO pageReqVO) {
        return contractRelationMapper.selectPage(pageReqVO);
    }

}
