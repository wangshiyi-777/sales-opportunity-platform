package com.company.sales.module.channel.dal.mysql.followup;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.followup.FollowUpDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.followup.vo.*;
import java.time.LocalDateTime;

/**
 * 商机跟进记录 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface FollowUpMapper extends BaseMapperX<FollowUpDO> {

    default FollowUpDO selectForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<FollowUpDO>().eq(FollowUpDO::getId, id).last("FOR UPDATE"));
    }

    default FollowUpDO selectIdempotent(Long opportunityId, Long authorUserId, LocalDateTime occurredTime,
                                        String method, String content) {
        return selectOne(new LambdaQueryWrapperX<FollowUpDO>()
                .eq(FollowUpDO::getOpportunityId, opportunityId)
                .eq(FollowUpDO::getAuthorUserId, authorUserId)
                .eq(FollowUpDO::getOccurredTime, occurredTime)
                .eq(FollowUpDO::getMethod, method)
                .eq(FollowUpDO::getContent, content)
                .last("LIMIT 1 FOR UPDATE"));
    }

    default FollowUpDO selectLatest(Long opportunityId) {
        return selectOne(new LambdaQueryWrapperX<FollowUpDO>()
                .eq(FollowUpDO::getOpportunityId, opportunityId)
                .orderByDesc(FollowUpDO::getOccurredTime)
                .orderByDesc(FollowUpDO::getId)
                .last("LIMIT 1 FOR UPDATE"));
    }

    default PageResult<FollowUpDO> selectPage(FollowUpPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<FollowUpDO>()
                .eqIfPresent(FollowUpDO::getOpportunityId, reqVO.getOpportunityId())
                .betweenIfPresent(FollowUpDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(FollowUpDO::getId));
    }

}
