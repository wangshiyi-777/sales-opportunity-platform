package com.company.sales.module.channel.dal.mysql.event;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.event.EventDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.event.vo.*;

/**
 * 业务时间线与关键状态事件 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface EventMapper extends BaseMapperX<EventDO> {

    default PageResult<EventDO> selectPage(EventPageReqVO reqVO, Set<String> hiddenTypes) {
        return selectPage(reqVO, new LambdaQueryWrapperX<EventDO>()
                .eqIfPresent(EventDO::getOpportunityId, reqVO.getOpportunityId())
                .inIfPresent(EventDO::getTargetType, reqVO.getTargetTypes())
                .inIfPresent(EventDO::getAction, reqVO.getActions())
                .eqIfPresent(EventDO::getActorUserId, reqVO.getActorUserId())
                .betweenIfPresent(EventDO::getCreateTime, reqVO.getCreateTime())
                .notIn(!hiddenTypes.isEmpty(), EventDO::getTargetType, hiddenTypes)
                .orderByDesc(EventDO::getId));
    }

}
