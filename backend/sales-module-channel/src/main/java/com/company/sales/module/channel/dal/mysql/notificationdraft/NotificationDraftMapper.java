package com.company.sales.module.channel.dal.mysql.notificationdraft;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.notificationdraft.NotificationDraftDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.notificationdraft.vo.*;

/**
 * 待人工确认的外部消息 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface NotificationDraftMapper extends BaseMapperX<NotificationDraftDO> {

    default PageResult<NotificationDraftDO> selectPage(NotificationDraftPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<NotificationDraftDO>()
                .eqIfPresent(NotificationDraftDO::getOpportunityId, reqVO.getOpportunityId())
                .eqIfPresent(NotificationDraftDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(NotificationDraftDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(NotificationDraftDO::getId));
    }

    default NotificationDraftDO selectByRequestKey(String requestKey) {
        return selectOne(NotificationDraftDO::getRequestKey, requestKey);
    }

}
