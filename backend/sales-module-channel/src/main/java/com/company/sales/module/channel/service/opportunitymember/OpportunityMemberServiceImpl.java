package com.company.sales.module.channel.service.opportunitymember;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.opportunitymember.vo.*;
import com.company.sales.module.channel.dal.dataobject.opportunitymember.OpportunityMemberDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.opportunitymember.OpportunityMemberMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 商机协作成员授权 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class OpportunityMemberServiceImpl implements OpportunityMemberService {

    @Resource
    private OpportunityMemberMapper opportunityMemberMapper;

    @Override
    public OpportunityMemberDO getOpportunityMember(Long id) {
        return opportunityMemberMapper.selectById(id);
    }

    @Override
    public PageResult<OpportunityMemberDO> getOpportunityMemberPage(OpportunityMemberPageReqVO pageReqVO) {
        return opportunityMemberMapper.selectPage(pageReqVO);
    }

}
