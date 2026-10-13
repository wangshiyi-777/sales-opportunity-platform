package com.company.sales.module.channel.service.event;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.event.vo.*;
import com.company.sales.module.channel.dal.dataobject.event.EventDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 业务时间线与关键状态事件 Service 接口
 *
 * @author 渠道经营平台
 */
public interface EventService {

    /**
     * 获得业务时间线与关键状态事件
     *
     * @param id 编号
     * @return 业务时间线与关键状态事件
     */
    EventDO getEvent(Long id);

    /**
     * 获得业务时间线与关键状态事件分页
     *
     * @param pageReqVO 分页查询
     * @return 业务时间线与关键状态事件分页
     */
    PageResult<EventDO> getEventPage(EventPageReqVO pageReqVO);

}
