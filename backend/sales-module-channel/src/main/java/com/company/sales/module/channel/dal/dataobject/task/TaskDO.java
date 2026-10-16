package com.company.sales.module.channel.dal.dataobject.task;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 内部跟进与催办待办 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_task")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TaskDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 商机编号；渠道级待办（还款承诺、诉讼时效）为空
     */
    private Long opportunityId;
    /**
     * 渠道主体编号，渠道级待办使用
     */
    private Long channelPartyId;
    /**
     * 待办负责人
     */
    private Long ownerUserId;
    /**
     * 来源提醒规则，人工创建可为空
     */
    private Long ruleId;
    /**
     * 租户内幂等键，规则目标和风险周期组成
     */
    private String dedupKey;
    /**
     * 跟进或风险类型编码
     */
    private String kind;
    /**
     * 关联业务资源类型
     */
    private String targetType;
    /**
     * 关联业务资源编号
     */
    private Long targetId;
    /**
     * 待办标题
     */
    private String title;
    /**
     * 风险与下一步动作
     */
    private String content;
    /**
     * 待办截止时间
     */
    private LocalDateTime dueTime;
    /**
     * 状态
     *
     */
    private String status;
    /**
     * 完成人
     */
    private Long completedBy;
    /**
     * 完成时间
     */
    private LocalDateTime completedTime;
    /**
     * 处理结果或催收反馈
     */
    private String result;
    /**
     * 并发版本
     */
    private Integer lockVersion;


}
