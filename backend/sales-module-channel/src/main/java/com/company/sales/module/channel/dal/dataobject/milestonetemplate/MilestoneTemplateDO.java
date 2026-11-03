package com.company.sales.module.channel.dal.dataobject.milestonetemplate;

import lombok.*;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 里程碑模板 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_milestone_template")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MilestoneTemplateDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 模板名称
     */
    private String name;
    /**
     * 步骤数组 JSON 字符串：[{"name":"需求设计","days":5}]，最后一步为终验
     */
    private String steps;
    /**
     * 是否默认模板
     */
    private Boolean isDefault;
    /**
     * 说明
     */
    private String remark;


}
