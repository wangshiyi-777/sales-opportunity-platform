package com.company.sales.module.channel.dal.mysql.dev;

import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.dal.dataobject.dev.AiReviewTaskDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * AI Review 任务 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface AiReviewTaskMapper extends BaseMapperX<AiReviewTaskDO> {

    default AiReviewTaskDO selectOne(Long repositoryId, Long changeRequestId, String headSha) {
        return selectOne(new LambdaQueryWrapperX<AiReviewTaskDO>()
                .eq(AiReviewTaskDO::getRepositoryId, repositoryId)
                .eq(AiReviewTaskDO::getChangeRequestId, changeRequestId)
                .eq(AiReviewTaskDO::getHeadSha, headSha));
    }

    default List<AiReviewTaskDO> selectByChangeRequest(Long repositoryId, Long changeRequestId) {
        return selectList(new LambdaQueryWrapperX<AiReviewTaskDO>()
                .eq(AiReviewTaskDO::getRepositoryId, repositoryId)
                .eq(AiReviewTaskDO::getChangeRequestId, changeRequestId)
                .orderByDesc(AiReviewTaskDO::getId));
    }

    default List<AiReviewTaskDO> selectPending(int limit) {
        List<AiReviewTaskDO> list = selectList(new LambdaQueryWrapperX<AiReviewTaskDO>()
                .eq(AiReviewTaskDO::getStatus, "pending").orderByAsc(AiReviewTaskDO::getId));
        return list.size() > limit ? list.subList(0, limit) : list;
    }

}
