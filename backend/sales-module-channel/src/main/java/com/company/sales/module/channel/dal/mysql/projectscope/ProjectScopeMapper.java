package com.company.sales.module.channel.dal.mysql.projectscope;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.projectscope.ProjectScopeDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.projectscope.vo.*;

/**
 * 已确认交付范围快照 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface ProjectScopeMapper extends BaseMapperX<ProjectScopeDO> {

    default PageResult<ProjectScopeDO> selectPage(ProjectScopePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectScopeDO>()
                .eqIfPresent(ProjectScopeDO::getProjectId, reqVO.getProjectId())
                .likeIfPresent(ProjectScopeDO::getName, reqVO.getName())
                .eqIfPresent(ProjectScopeDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ProjectScopeDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ProjectScopeDO::getId));
    }

}
