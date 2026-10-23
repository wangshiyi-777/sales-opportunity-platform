package com.company.sales.module.channel.dal.mysql.risksnooze;

import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.dal.dataobject.risksnooze.RiskSnoozeDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.List;

/**
 * 待办静默 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface RiskSnoozeMapper extends BaseMapperX<RiskSnoozeDO> {

    default RiskSnoozeDO selectByFingerprint(String fingerprint) {
        return selectOne(new LambdaQueryWrapperX<RiskSnoozeDO>().eq(RiskSnoozeDO::getFingerprint, fingerprint));
    }

    /** 生效中的静默：until_date 为空（不再提醒）或还没到期 */
    default List<RiskSnoozeDO> selectActive() {
        return selectList(new LambdaQueryWrapperX<RiskSnoozeDO>()
                .and(wrapper -> wrapper.isNull(RiskSnoozeDO::getUntilDate)
                        .or().ge(RiskSnoozeDO::getUntilDate, LocalDate.now())));
    }

}
