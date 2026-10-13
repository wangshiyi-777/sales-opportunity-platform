package com.company.sales.module.channel.service.reminderrule;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.reminderrule.vo.*;
import com.company.sales.module.channel.dal.dataobject.reminderrule.ReminderRuleDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 租户业务提醒规则 Service 接口
 *
 * @author 渠道经营平台
 */
public interface ReminderRuleService {

    /**
     * 创建租户业务提醒规则
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createReminderRule(@Valid ReminderRuleSaveReqVO createReqVO);

    /**
     * 更新租户业务提醒规则
     *
     * @param updateReqVO 更新信息
     */
    void updateReminderRule(@Valid ReminderRuleSaveReqVO updateReqVO);

    /**
     * 删除租户业务提醒规则
     *
     * @param id 编号
     */
    void deleteReminderRule(Long id);


    /**
     * 获得租户业务提醒规则
     *
     * @param id 编号
     * @return 租户业务提醒规则
     */
    ReminderRuleDO getReminderRule(Long id);

    /**
     * 获得租户业务提醒规则分页
     *
     * @param pageReqVO 分页查询
     * @return 租户业务提醒规则分页
     */
    PageResult<ReminderRuleDO> getReminderRulePage(ReminderRulePageReqVO pageReqVO);

}
