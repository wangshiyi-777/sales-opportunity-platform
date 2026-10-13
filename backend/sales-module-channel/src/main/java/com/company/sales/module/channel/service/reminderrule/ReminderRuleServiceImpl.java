package com.company.sales.module.channel.service.reminderrule;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.reminderrule.vo.*;
import com.company.sales.module.channel.dal.dataobject.reminderrule.ReminderRuleDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.reminderrule.ReminderRuleMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 租户业务提醒规则 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class ReminderRuleServiceImpl implements ReminderRuleService {

    @Resource
    private ReminderRuleMapper reminderRuleMapper;

    @Resource
    private com.company.sales.module.channel.service.ChannelBasicDataGuard basicDataGuard;

    @Override
    public Long createReminderRule(ReminderRuleSaveReqVO createReqVO) {
        basicDataGuard.validateReminderConfiguration(createReqVO);
        createReqVO.setId(null);
        // 插入
        ReminderRuleDO reminderRule = BeanUtils.toBean(createReqVO, ReminderRuleDO.class);
        reminderRuleMapper.insert(reminderRule);

        // 返回
        return reminderRule.getId();
    }

    @Override
    public void updateReminderRule(ReminderRuleSaveReqVO updateReqVO) {
        basicDataGuard.validateReminderConfiguration(updateReqVO);
        // 校验存在
        validateReminderRuleExists(updateReqVO.getId());
        // 更新
        ReminderRuleDO updateObj = BeanUtils.toBean(updateReqVO, ReminderRuleDO.class);
        reminderRuleMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteReminderRule(Long id) {
        basicDataGuard.assertRuleNotReferenced(id);
        // 校验存在
        validateReminderRuleExists(id);
        // 删除
        reminderRuleMapper.deleteById(id);
    }


    private void validateReminderRuleExists(Long id) {
        if (reminderRuleMapper.selectById(id) == null) {
            throw exception(REMINDER_RULE_NOT_EXISTS);
        }
    }

    @Override
    public ReminderRuleDO getReminderRule(Long id) {
        return reminderRuleMapper.selectById(id);
    }

    @Override
    public PageResult<ReminderRuleDO> getReminderRulePage(ReminderRulePageReqVO pageReqVO) {
        return reminderRuleMapper.selectPage(pageReqVO);
    }

}
