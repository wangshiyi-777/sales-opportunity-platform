package com.company.sales.module.channel.dal.mysql.push;

import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.dal.dataobject.push.PushLogDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 渠道主动推送流水 Mapper
 */
@Mapper
public interface PushLogMapper extends BaseMapperX<PushLogDO> {

    default PushLogDO selectByDedupKey(String dedupKey) {
        return selectOne(new LambdaQueryWrapperX<PushLogDO>()
                .eq(PushLogDO::getDedupKey, dedupKey)
                .last("LIMIT 1"));
    }
}
