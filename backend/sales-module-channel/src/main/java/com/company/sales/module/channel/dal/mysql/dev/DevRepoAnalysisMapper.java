package com.company.sales.module.channel.dal.mysql.dev;

import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepoAnalysisDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 仓库 AI 深度分析 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface DevRepoAnalysisMapper extends BaseMapperX<DevRepoAnalysisDO> {

    default DevRepoAnalysisDO selectLatest(Long repositoryId) {
        return selectOne(new LambdaQueryWrapperX<DevRepoAnalysisDO>()
                .eq(DevRepoAnalysisDO::getRepositoryId, repositoryId)
                .orderByDesc(DevRepoAnalysisDO::getId).last("LIMIT 1"));
    }

    default List<DevRepoAnalysisDO> selectByRepository(Long repositoryId) {
        return selectList(new LambdaQueryWrapperX<DevRepoAnalysisDO>()
                .eq(DevRepoAnalysisDO::getRepositoryId, repositoryId).orderByDesc(DevRepoAnalysisDO::getId));
    }

}
