package com.company.sales.module.channel.service.contractparty;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.contractparty.vo.*;
import com.company.sales.module.channel.dal.dataobject.contractparty.ContractPartyDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.contractparty.ContractPartyMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 合同参与主体 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class ContractPartyServiceImpl implements ContractPartyService {

    @Resource
    private ContractPartyMapper contractPartyMapper;

    @Override
    public ContractPartyDO getContractParty(Long id) {
        return contractPartyMapper.selectById(id);
    }

    @Override
    public PageResult<ContractPartyDO> getContractPartyPage(ContractPartyPageReqVO pageReqVO) {
        return contractPartyMapper.selectPage(pageReqVO);
    }

}
