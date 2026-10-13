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


}
