package com.company.sales.module.channel.service.task;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.task.vo.*;
import com.company.sales.module.channel.dal.dataobject.task.TaskDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.task.TaskMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 内部跟进与催办待办 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class TaskServiceImpl implements TaskService {

    @Resource
    private TaskMapper taskMapper;

    @Override
    public TaskDO getTask(Long id) {
        return taskMapper.selectById(id);
    }

    @Override
    public PageResult<TaskDO> getTaskPage(TaskPageReqVO pageReqVO) {
        return taskMapper.selectPage(pageReqVO);
    }

}
