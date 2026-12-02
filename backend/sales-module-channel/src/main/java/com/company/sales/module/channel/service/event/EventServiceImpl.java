package com.company.sales.module.channel.service.event;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.event.vo.*;
import com.company.sales.module.channel.dal.dataobject.event.EventDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.event.EventMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 业务时间线与关键状态事件 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class EventServiceImpl implements EventService {

    @Resource
    private com.company.sales.module.channel.service.permission.ChannelPriceMasker priceMasker;

    @Resource
    private EventMapper eventMapper;

    @Override
    public EventDO getEvent(Long id) {
        return priceMasker.maskEvent(eventMapper.selectById(id));
    }

    @Override
    public PageResult<EventDO> getEventPage(EventPageReqVO pageReqVO) {
        PageResult<EventDO> page = eventMapper.selectPage(pageReqVO, priceMasker.hiddenEventTypes());
        page.getList().forEach(priceMasker::maskEvent);
        return page;
    }

}
