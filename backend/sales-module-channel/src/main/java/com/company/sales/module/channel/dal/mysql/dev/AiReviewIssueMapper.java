package com.company.sales.module.channel.dal.mysql.dev;

import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.dal.dataobject.dev.AiReviewIssueDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * AI Review 问题 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface AiReviewIssueMapper extends BaseMapperX<AiReviewIssueDO> {

    default List<AiReviewIssueDO> selectByTask(Long taskId) {
        return selectList(new LambdaQueryWrapperX<AiReviewIssueDO>()
                .eq(AiReviewIssueDO::getTaskId, taskId).orderByAsc(AiReviewIssueDO::getId));
    }

    /** 同一合并请求下还没处理的问题（用来判断后续版本是否已修复） */
    default List<AiReviewIssueDO> selectOpenByChangeRequest(Long repositoryId, Long changeRequestId) {
        return selectList(new LambdaQueryWrapperX<AiReviewIssueDO>()
                .eq(AiReviewIssueDO::getRepositoryId, repositoryId)
                .eq(AiReviewIssueDO::getChangeRequestId, changeRequestId)
                .in(AiReviewIssueDO::getStatus, List.of("open", "adopted"))
                .orderByAsc(AiReviewIssueDO::getId));
    }

}
