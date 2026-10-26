package com.company.sales.module.channel.dal.mysql.dev;

import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 代码仓库目录 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface DevRepositoryMapper extends BaseMapperX<DevRepositoryDO> {

    default DevRepositoryDO selectByCodeupId(Long codeupRepositoryId) {
        return selectOne(new LambdaQueryWrapperX<DevRepositoryDO>()
                .eq(DevRepositoryDO::getCodeupRepositoryId, codeupRepositoryId));
    }

    /** 增量同步用：最近活动时间晚于上次同步的仓库 */
    default List<DevRepositoryDO> selectByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<DevRepositoryDO>()
                .eq(DevRepositoryDO::getProjectId, projectId).orderByAsc(DevRepositoryDO::getId));
    }

    default List<DevRepositoryDO> selectActiveAfter(LocalDateTime time) {
        return selectList(new LambdaQueryWrapperX<DevRepositoryDO>()
                .eq(DevRepositoryDO::getRemoteDeleted, false).gt(DevRepositoryDO::getLastActivityAt, time)
                .orderByDesc(DevRepositoryDO::getLastActivityAt));
    }

}
