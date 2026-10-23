package com.company.sales.module.channel.dal.dataobject.risksnooze;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;
import lombok.*;

import java.time.LocalDate;

/**
 * 待办静默（稍后提醒 / 不再提醒这件事）DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_risk_snooze")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RiskSnoozeDO extends TenantBaseDO {

    @TableId
    private Long id;
    private String kind;
    private Long opportunityId;
    private Long channelPartyId;
    /** kind|targetType|targetId|dueTime：情况变了（比如又出现新的逾期）就重新提醒 */
    private String fingerprint;
    /** 静默到哪天；为空表示不再提醒（直到情况变化） */
    private LocalDate untilDate;

}
