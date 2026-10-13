package com.company.sales.module.channel.service.projectscope;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.projectscope.vo.*;
import com.company.sales.module.channel.dal.dataobject.projectscope.ProjectScopeDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 已确认交付范围快照 Service 接口
 *
 * @author 渠道经营平台
 */
public interface ProjectScopeService {

    /**
     * 获得已确认交付范围快照
     *
     * @param id 编号
     * @return 已确认交付范围快照
     */
    ProjectScopeDO getProjectScope(Long id);

    /**
     * 获得已确认交付范围快照分页
     *
     * @param pageReqVO 分页查询
     * @return 已确认交付范围快照分页
     */
    PageResult<ProjectScopeDO> getProjectScopePage(ProjectScopePageReqVO pageReqVO);

}
