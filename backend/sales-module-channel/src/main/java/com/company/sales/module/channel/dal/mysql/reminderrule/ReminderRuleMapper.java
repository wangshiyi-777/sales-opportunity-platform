package com.company.sales.module.channel.dal.mysql.reminderrule;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.reminderrule.ReminderRuleDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.reminderrule.vo.*;

/**
 * 租户业务提醒规则 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface ReminderRuleMapper extends BaseMapperX<ReminderRuleDO> {

    default PageResult<ReminderRuleDO> selectPage(ReminderRulePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ReminderRuleDO>()
                .eqIfPresent(ReminderRuleDO::getCode, reqVO.getCode())
                .likeIfPresent(ReminderRuleDO::getName, reqVO.getName())
                .eqIfPresent(ReminderRuleDO::getKind, reqVO.getKind())
                .betweenIfPresent(ReminderRuleDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ReminderRuleDO::getId));
    }

}
