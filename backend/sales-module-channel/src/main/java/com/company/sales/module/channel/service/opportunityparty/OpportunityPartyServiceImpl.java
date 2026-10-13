package com.company.sales.module.channel.service.opportunityparty;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.opportunityparty.vo.*;
import com.company.sales.module.channel.dal.dataobject.opportunityparty.OpportunityPartyDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.opportunityparty.OpportunityPartyMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 商机参与方与角色 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class OpportunityPartyServiceImpl implements OpportunityPartyService {

    @Resource
    private OpportunityPartyMapper opportunityPartyMapper;

    @Override
    public OpportunityPartyDO getOpportunityParty(Long id) {
        return opportunityPartyMapper.selectById(id);
    }

    @Override
    public PageResult<OpportunityPartyDO> getOpportunityPartyPage(OpportunityPartyPageReqVO pageReqVO) {
        return opportunityPartyMapper.selectPage(pageReqVO);
    }

}
