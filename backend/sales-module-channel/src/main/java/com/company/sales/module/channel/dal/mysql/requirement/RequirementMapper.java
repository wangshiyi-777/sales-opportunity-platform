package com.company.sales.module.channel.dal.mysql.requirement;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.requirement.RequirementDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.requirement.vo.*;

/**
 * 需求与待确认问题 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface RequirementMapper extends BaseMapperX<RequirementDO> {

    default RequirementDO selectForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<RequirementDO>().eq(RequirementDO::getId, id).last("FOR UPDATE"));
    }

    default PageResult<RequirementDO> selectPage(RequirementPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<RequirementDO>()
                .eqIfPresent(RequirementDO::getOpportunityId, reqVO.getOpportunityId())
                .eqIfPresent(RequirementDO::getKind, reqVO.getKind())
                .eqIfPresent(RequirementDO::getTitle, reqVO.getTitle())
                .eqIfPresent(RequirementDO::getStatus, reqVO.getStatus())
                .eqIfPresent(RequirementDO::getOwnerUserId, reqVO.getOwnerUserId())
                .betweenIfPresent(RequirementDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(RequirementDO::getId));
    }

}
