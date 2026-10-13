package com.company.sales.module.channel.dal.mysql.project;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.project.ProjectDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.project.vo.*;

/**
 * 交付项目 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface ProjectMapper extends BaseMapperX<ProjectDO> {

    default ProjectDO selectForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<ProjectDO>().eq(ProjectDO::getId, id).last("FOR UPDATE"));
    }

    default PageResult<ProjectDO> selectPage(ProjectPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectDO>()
                .eqIfPresent(ProjectDO::getOpportunityId, reqVO.getOpportunityId())
                .eqIfPresent(ProjectDO::getCode, reqVO.getCode())
                .likeIfPresent(ProjectDO::getName, reqVO.getName())
                .eqIfPresent(ProjectDO::getOwnerUserId, reqVO.getOwnerUserId())
                .eqIfPresent(ProjectDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ProjectDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ProjectDO::getId));
    }

}
