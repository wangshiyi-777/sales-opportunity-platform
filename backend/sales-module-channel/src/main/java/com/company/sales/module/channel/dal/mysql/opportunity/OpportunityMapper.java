package com.company.sales.module.channel.dal.mysql.opportunity;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.opportunity.OpportunityDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.opportunity.vo.*;

/**
 * 渠道商机 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface OpportunityMapper extends BaseMapperX<OpportunityDO> {

    default OpportunityDO selectForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<OpportunityDO>().eq(OpportunityDO::getId, id).last("FOR UPDATE"));
    }

    default PageResult<OpportunityDO> selectPage(OpportunityPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<OpportunityDO>()
                .eqIfPresent(OpportunityDO::getCode, reqVO.getCode())
                .likeIfPresent(OpportunityDO::getName, reqVO.getName())
                .eqIfPresent(OpportunityDO::getOwnerUserId, reqVO.getOwnerUserId())
                .eqIfPresent(OpportunityDO::getStage, reqVO.getStage())
                .betweenIfPresent(OpportunityDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(OpportunityDO::getId));
    }

}
