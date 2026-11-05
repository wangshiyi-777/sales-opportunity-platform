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

    /**
     * 最近一次分析。
     *
     * <p><b>按时间取，不按 id 取。</b> 这张表的 AUTO_INCREMENT 被重置过（历史重建），
     * 老记录 id 反而更大（老失败记录 315、今天成功的记录 47），
     * 按 id DESC 会永远拿到那条老的失败记录——列表里「（汇总失败）」怎么重跑都消不掉。
     */
    default DevRepoAnalysisDO selectLatest(Long repositoryId) {
        return selectOne(new LambdaQueryWrapperX<DevRepoAnalysisDO>()
                .eq(DevRepoAnalysisDO::getRepositoryId, repositoryId)
                .last("ORDER BY COALESCE(finished_time, create_time) DESC, id DESC LIMIT 1"));
    }

    /** 历史：同样按时间排（trimHistory 依赖这个顺序保留最近几份） */
    default List<DevRepoAnalysisDO> selectByRepository(Long repositoryId) {
        return selectList(new LambdaQueryWrapperX<DevRepoAnalysisDO>()
                .eq(DevRepoAnalysisDO::getRepositoryId, repositoryId)
                .last("ORDER BY COALESCE(finished_time, create_time) DESC, id DESC"));
    }

}
