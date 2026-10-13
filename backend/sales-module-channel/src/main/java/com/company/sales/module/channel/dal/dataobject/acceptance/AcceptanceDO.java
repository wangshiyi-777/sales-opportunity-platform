package com.company.sales.module.channel.dal.dataobject.acceptance;

import java.time.LocalDate;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 项目验收记录 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_acceptance")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AcceptanceDO extends TenantBaseDO {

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
     * 里程碑或验收名称
     */
    private String name;
    /**
     * 类型：milestone阶段、final最终
     *
     */
    private String kind;
    /**
     * 状态：pending、passed、failed
     *
     */
    private String status;
    /**
     * 计划验收日期
     */
    private LocalDate plannedDate;
    /**
     * 实际验收时间
     */
    private LocalDateTime completedTime;
    /**
     * 录入验收用户
     */
    private Long confirmedBy;
    /**
     * 客户验收联系人
     */
    private Long confirmedContactId;
    /**
     * 验收结论或待整改项
     */
    private String result;
    /**
     * 验收附件编号数组
     */
    private String attachmentFileIds;


}
