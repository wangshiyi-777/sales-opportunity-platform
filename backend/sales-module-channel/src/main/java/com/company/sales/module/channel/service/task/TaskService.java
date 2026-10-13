package com.company.sales.module.channel.service.task;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.task.vo.*;
import com.company.sales.module.channel.dal.dataobject.task.TaskDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 内部跟进与催办待办 Service 接口
 *
 * @author 渠道经营平台
 */
public interface TaskService {

    /**
     * 获得内部跟进与催办待办
     *
     * @param id 编号
     * @return 内部跟进与催办待办
     */
    TaskDO getTask(Long id);

    /**
     * 获得内部跟进与催办待办分页
     *
     * @param pageReqVO 分页查询
     * @return 内部跟进与催办待办分页
     */
    PageResult<TaskDO> getTaskPage(TaskPageReqVO pageReqVO);

}
