package com.company.sales.module.channel.service.notificationdraft;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.notificationdraft.vo.*;
import com.company.sales.module.channel.dal.dataobject.notificationdraft.NotificationDraftDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 待人工确认的外部消息 Service 接口
 *
 * @author 渠道经营平台
 */
public interface NotificationDraftService {

    /**
     * 创建外部消息草稿
     *
     * @param req 创建请求
     * @return 草稿编号
     */
    Long createNotificationDraft(NotificationDraftCreateReqVO req);

    /**
     * 修改外部消息草稿（仅草稿状态可改；修改正文或收件人会使原确认失效）
     *
     * @param req 修改请求
     */
    void updateNotificationDraft(NotificationDraftUpdateReqVO req);

    /**
     * 状态迁移：草稿→已批准（人工确认）；已批准→已发送；草稿/已批准→已取消
     *
     * @param req 状态迁移请求
     */
    void changeStatus(ChannelStatusReqVO req);

    /**
     * 获得待人工确认的外部消息
     *
     * @param id 编号
     * @return 待人工确认的外部消息
     */
    NotificationDraftDO getNotificationDraft(Long id);

    /**
     * 获得待人工确认的外部消息分页
     *
     * @param pageReqVO 分页查询
     * @return 待人工确认的外部消息分页
     */
    PageResult<NotificationDraftDO> getNotificationDraftPage(NotificationDraftPageReqVO pageReqVO);

}
