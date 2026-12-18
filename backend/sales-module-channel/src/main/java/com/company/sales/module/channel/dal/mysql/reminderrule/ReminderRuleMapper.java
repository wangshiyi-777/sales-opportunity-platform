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

    /**
     * 当前生效的规则：线上按单租户运行（MyBatis 不自动带租户条件），历史 0 租户与当前租户各有一套，
     * 同一种提醒会被算两遍、设置页出现重复行。只取当前租户与 0 租户，同一 kind 优先当前租户。
     */
    default java.util.List<ReminderRuleDO> selectEffective(Long tenantId) {
        java.util.List<ReminderRuleDO> rows = selectList(new LambdaQueryWrapperX<ReminderRuleDO>()
                .in(ReminderRuleDO::getTenantId, tenantId, 0L)
                .orderByAsc(ReminderRuleDO::getId));
        java.util.Map<String, ReminderRuleDO> byKind = new java.util.LinkedHashMap<>();
        for (ReminderRuleDO row : rows) {
            ReminderRuleDO kept = byKind.get(row.getKind());
            if (kept == null || (!java.util.Objects.equals(kept.getTenantId(), tenantId)
                    && java.util.Objects.equals(row.getTenantId(), tenantId))) {
                byKind.put(row.getKind(), row);
            }
        }
        return new java.util.ArrayList<>(byKind.values());
    }

    default PageResult<ReminderRuleDO> selectPage(ReminderRulePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ReminderRuleDO>()
                .eqIfPresent(ReminderRuleDO::getCode, reqVO.getCode())
                .likeIfPresent(ReminderRuleDO::getName, reqVO.getName())
                .eqIfPresent(ReminderRuleDO::getKind, reqVO.getKind())
                .betweenIfPresent(ReminderRuleDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ReminderRuleDO::getId));
    }

}
