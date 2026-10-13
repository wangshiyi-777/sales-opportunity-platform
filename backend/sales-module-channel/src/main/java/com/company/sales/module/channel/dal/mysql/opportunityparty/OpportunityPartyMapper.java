package com.company.sales.module.channel.dal.mysql.opportunityparty;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.opportunityparty.OpportunityPartyDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.opportunityparty.vo.*;

/**
 * 商机参与方与角色 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface OpportunityPartyMapper extends BaseMapperX<OpportunityPartyDO> {

    default PageResult<OpportunityPartyDO> selectPage(OpportunityPartyPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<OpportunityPartyDO>()
                .eqIfPresent(OpportunityPartyDO::getOpportunityId, reqVO.getOpportunityId())
                .eqIfPresent(OpportunityPartyDO::getPartyId, reqVO.getPartyId())
                .eqIfPresent(OpportunityPartyDO::getRole, reqVO.getRole())
                .betweenIfPresent(OpportunityPartyDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(OpportunityPartyDO::getId));
    }

}
