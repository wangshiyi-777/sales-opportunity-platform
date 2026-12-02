package com.company.sales.module.channel.dal.dataobject.change;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 项目需求变更单 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_change")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChangeDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 项目编号
     */
    private Long projectId;
    /**
     * 变更单编码
     */
    private String code;
    /**
     * 变更标题
     */
    private String title;
    /**
     * 提出人对应联系人
     */
    private Long requestedContactId;
    /**
     * 提出时间
     */
    private LocalDateTime requestedTime;
    /**
     * 评估负责人
     */
    private Long ownerUserId;
    /**
     * 状态
     *
     */
    private String status;
    /**
     * 变更需求说明
     */
    private String description;
    /**
     * 范围、交期与依赖影响
     */
    private String impactSummary;
    /**
     * 工期增减天数，未知为空
     */
    private Integer scheduleDeltaDays;
    /**
     * 我方成本增减评估
     */
    private BigDecimal ourCostDelta;
    /**
     * 我方结算报价增减评估
     */
    private BigDecimal settlementQuoteDelta;
    /**
     * 渠道对外报价增减，未知为空
     */
    private BigDecimal externalQuoteDelta;
    /**
     * 评估人
     */
    private Long assessedBy;
    /**
     * 评估完成时间
     */
    private LocalDateTime assessedTime;
    /**
     * 录入外部确认的内部用户
     */
    private Long confirmedBy;
    /**
     * 外部确认联系人
     */
    private Long confirmedContactId;
    /**
     * 确认时间
     */
    private LocalDateTime confirmedTime;
    /**
     * 客户确认依据
     */
    private String confirmationEvidence;
    /**
     * 变更及确认附件编号数组
     */
    private String attachmentFileIds;
    /**
     * 并发版本
     */
    private Integer lockVersion;


    private BigDecimal estimatedManDays;
    private String settleMode;
    private BigDecimal settledAmount;
    private Long adjustmentId;
    private Boolean scheduleShifted;
    private Boolean priceApplied;
}
