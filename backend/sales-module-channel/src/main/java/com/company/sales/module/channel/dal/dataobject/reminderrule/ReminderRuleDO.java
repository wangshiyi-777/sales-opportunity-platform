package com.company.sales.module.channel.dal.dataobject.reminderrule;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 租户业务提醒规则 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_reminder_rule")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReminderRuleDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 规则编码
     */
    private String code;
    /**
     * 规则名称
     */
    private String name;
    /**
     * 类型
     *
     */
    private String kind;
    /**
     * 是否启用
     *
     */
    private Boolean enabled;
    /**
     * 阈值天数，由对应规则解释
     */
    private Integer thresholdDays;
    /**
     * 持续风险再次提醒间隔天数
     */
    private Integer repeatIntervalDays;
    /**
     * 通知渠道数组，默认仅internal_task
     */
    private String notifyChannels;
    /**
     * 附加规则参数
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String parameters;
    /**
     * 规则说明
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;


}
