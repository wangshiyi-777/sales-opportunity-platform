package com.company.sales.module.channel.dal.mysql.task;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.task.TaskDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.task.vo.*;

/**
 * 内部跟进与催办待办 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface TaskMapper extends BaseMapperX<TaskDO> {

    default TaskDO selectForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<TaskDO>().eq(TaskDO::getId, id).last("FOR UPDATE"));
    }

    default PageResult<TaskDO> selectPage(TaskPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<TaskDO>()
                .eqIfPresent(TaskDO::getOpportunityId, reqVO.getOpportunityId())
                .eqIfPresent(TaskDO::getOwnerUserId, reqVO.getOwnerUserId())
                .eqIfPresent(TaskDO::getKind, reqVO.getKind())
                .eqIfPresent(TaskDO::getTitle, reqVO.getTitle())
                .eqIfPresent(TaskDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(TaskDO::getCreateTime, reqVO.getCreateTime())
                // 待办箱按紧急程度：未处理的在前，到期越早越靠前
                .last("ORDER BY status NOT IN ('pending','processing'), due_time IS NULL, due_time, id DESC"));
    }

}
