package com.company.sales.module.channel.dal.dataobject.project;

import java.time.LocalDate;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 交付项目 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_project")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 来源商机编号
     */
    private Long opportunityId;
    /**
     * 本方合同，可先交付后签署
     */
    private Long ownContractId;
    /**
     * 已确认的基线方案版本
     */
    private Long baselineSolutionVersionId;
    /**
     * 项目编码
     */
    private String code;
    /**
     * 项目名称
     */
    private String name;
    /**
     * 交付负责人
     */
    private Long ownerUserId;
    /**
     * 状态
     *
     */
    private String status;
    /**
     * 是否定开（要写代码）
     */
    private Boolean needDev;
    /**
     * 是否内部项目（如本平台自身），不参与经营统计
     */
    private Boolean internal;
    /**
     * 原表「公司进展」原文
     */
    private String devStatusText;
    /**
     * excel 导入自动建、manual 手工建、convert 商机转项目
     */
    private String source;
    /**
     * AI Review 审查要点，可覆盖默认
     */
    private String reviewRules;
    /**
     * 计划开始日期
     */
    private LocalDate plannedStartDate;
    /**
     * 计划结束日期
     */
    private LocalDate plannedEndDate;
    /**
     * 实际开始日期
     */
    private LocalDate actualStartDate;
    /**
     * 实际结束日期
     */
    private LocalDate actualEndDate;
    /**
     * 项目备注
     */
    private String remark;
    /**
     * 并发版本
     */
    private Integer lockVersion;


    private java.math.BigDecimal budgetManDays;
    private java.math.BigDecimal manDayFactorSnapshot;
    private java.math.BigDecimal manDayCostSnapshot;
    private java.math.BigDecimal manualManDaysOverride;
    private java.math.BigDecimal frozenUsedManDays;
    private java.math.BigDecimal frozenInternalLaborCost;
    private String paymentHandoverNote;

}
