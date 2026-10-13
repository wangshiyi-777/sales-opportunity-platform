package com.company.sales.module.channel.dal.dataobject.event;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 业务时间线与关键状态事件 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_event")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EventDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 商机编号，用于统一时间线
     */
    private Long opportunityId;
    /**
     * 事件所属业务资源类型
     */
    private String targetType;
    /**
     * 事件所属业务资源编号
     */
    private Long targetId;
    /**
     * 动作
     */
    private String action;
    /**
     * 操作用户，系统任务填0
     */
    private Long actorUserId;
    /**
     * 事件发生时间
     */
    private LocalDateTime occurredTime;
    /**
     * 关键字段变更前快照
     */
    private String beforeState;
    /**
     * 关键字段变更后快照
     */
    private String afterState;
    /**
     * 可读事件摘要
     */
    private String summary;
    /**
     * 事件幂等键
     */
    private String requestKey;
    /**
     * 关联AI调用编号
     */
    private Long aiRunId;


}
