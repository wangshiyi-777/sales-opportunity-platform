package com.company.sales.module.channel.dal.dataobject.projectscope;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 已确认交付范围快照 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_project_scope")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectScopeDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 交付项目编号
     */
    private Long projectId;
    /**
     * 来源
     *
     */
    private String sourceType;
    /**
     * 来源功能或变更明细编号
     */
    private Long sourceItemId;
    /**
     * 确认功能名称快照
     */
    private String name;
    /**
     * 确认范围快照
     */
    private String description;
    /**
     * 验收标准快照
     */
    private String acceptanceCriteria;
    /**
     * 状态：active有效、removed经确认移除
     *
     */
    private String status;
    /**
     * 确认录入用户
     */
    private Long confirmedBy;
    /**
     * 范围确认时间
     */
    private LocalDateTime confirmedTime;


}
