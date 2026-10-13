package com.company.sales.module.channel.dal.dataobject.changeitem;

import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 项目变更明细 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_change_item")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChangeItemDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 变更单编号
     */
    private Long changeId;
    /**
     * 单内序号
     */
    private Integer itemNo;
    /**
     * 动作
     *
     */
    private String action;
    /**
     * 修改或移除的原交付范围编号
     */
    private Long originalScopeId;
    /**
     * 变更后功能名称快照
     */
    private String name;
    /**
     * 变更范围描述
     */
    private String description;
    /**
     * 变更验收标准
     */
    private String acceptanceCriteria;
    /**
     * 人天增减评估
     */
    private BigDecimal estimatedDaysDelta;


}
