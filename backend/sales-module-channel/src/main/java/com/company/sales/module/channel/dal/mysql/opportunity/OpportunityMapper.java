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

    /** 「关注」分页用：不分页，带原有搜索条件 + 指定编号（编号过多时调用方分批） */
    default List<OpportunityDO> selectListByIds(OpportunityPageReqVO reqVO, Collection<Long> ids) {
        return selectList(new LambdaQueryWrapperX<OpportunityDO>()
                .eqIfPresent(OpportunityDO::getCode, reqVO.getCode())
                .likeIfPresent(OpportunityDO::getName, reqVO.getName())
                .eqIfPresent(OpportunityDO::getOwnerUserId, reqVO.getOwnerUserId())
                .eqIfPresent(OpportunityDO::getStage, reqVO.getStage())
                .betweenIfPresent(OpportunityDO::getCreateTime, reqVO.getCreateTime())
                .in(OpportunityDO::getId, ids));
    }

}
