package com.company.sales.module.channel.dal.mysql.push;

import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.dal.dataobject.push.PushEndpointDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 渠道主动推送端点 Mapper
 */
@Mapper
public interface PushEndpointMapper extends BaseMapperX<PushEndpointDO> {

    default PushEndpointDO selectByUserAndPlatform(Long userId, String platform) {
        return selectOne(new LambdaQueryWrapperX<PushEndpointDO>()
                .eq(PushEndpointDO::getUserId, userId)
                .eq(PushEndpointDO::getPlatform, platform)
                .last("LIMIT 1"));
    }

    default List<PushEndpointDO> selectByUserId(Long userId) {
        return selectList(new LambdaQueryWrapperX<PushEndpointDO>()
                .eq(PushEndpointDO::getUserId, userId)
                .orderByAsc(PushEndpointDO::getId));
    }

    default List<PushEndpointDO> selectEnabled() {
        return selectList(new LambdaQueryWrapperX<PushEndpointDO>()
                .eq(PushEndpointDO::getEnabled, Boolean.TRUE)
                .orderByAsc(PushEndpointDO::getId));
    }
}
