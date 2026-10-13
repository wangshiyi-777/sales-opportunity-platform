package com.company.sales.module.channel.service.project;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.project.vo.*;
import com.company.sales.module.channel.dal.dataobject.project.ProjectDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 交付项目 Service 接口
 *
 * @author 渠道经营平台
 */
public interface ProjectService {

    /**
     * 获得交付项目
     *
     * @param id 编号
     * @return 交付项目
     */
    ProjectDO getProject(Long id);

    /**
     * 获得交付项目分页
     *
     * @param pageReqVO 分页查询
     * @return 交付项目分页
     */
    PageResult<ProjectDO> getProjectPage(ProjectPageReqVO pageReqVO);

}
