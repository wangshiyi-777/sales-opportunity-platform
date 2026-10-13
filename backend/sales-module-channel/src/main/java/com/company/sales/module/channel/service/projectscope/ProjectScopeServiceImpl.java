package com.company.sales.module.channel.service.projectscope;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.projectscope.vo.*;
import com.company.sales.module.channel.dal.dataobject.projectscope.ProjectScopeDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.projectscope.ProjectScopeMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 已确认交付范围快照 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class ProjectScopeServiceImpl implements ProjectScopeService {

    @Resource
    private ProjectScopeMapper projectScopeMapper;

    @Override
    public ProjectScopeDO getProjectScope(Long id) {
        return projectScopeMapper.selectById(id);
    }

    @Override
    public PageResult<ProjectScopeDO> getProjectScopePage(ProjectScopePageReqVO pageReqVO) {
        return projectScopeMapper.selectPage(pageReqVO);
    }

}
