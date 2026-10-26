package com.company.sales.module.channel.dal.mysql.dev;

import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepoMatchDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 仓库匹配推荐 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface DevRepoMatchMapper extends BaseMapperX<DevRepoMatchDO> {

    default List<DevRepoMatchDO> selectByRepository(Long repositoryId) {
        return selectList(new LambdaQueryWrapperX<DevRepoMatchDO>()
                .eq(DevRepoMatchDO::getRepositoryId, repositoryId)
                .orderByDesc(DevRepoMatchDO::getRuleScore).orderByAsc(DevRepoMatchDO::getId));
    }

    default DevRepoMatchDO selectOne(Long repositoryId, String candidateType, Long candidateId) {
        return selectOne(new LambdaQueryWrapperX<DevRepoMatchDO>()
                .eq(DevRepoMatchDO::getRepositoryId, repositoryId)
                .eq(DevRepoMatchDO::getCandidateType, candidateType)
                .eq(DevRepoMatchDO::getCandidateId, candidateId));
    }

    /** 清掉这个仓库的旧推荐（重新推荐时） */
    default void deleteByRepository(Long repositoryId) {
        delete(new LambdaQueryWrapperX<DevRepoMatchDO>().eq(DevRepoMatchDO::getRepositoryId, repositoryId));
    }

}
