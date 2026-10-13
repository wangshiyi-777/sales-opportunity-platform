package com.company.sales.module.channel.dal.dataobject.solutionitem;

import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 版本化功能清单明细 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_solution_item")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SolutionItemDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 方案版本编号
     */
    private Long solutionVersionId;
    /**
     * 来源需求编号
     */
    private Long requirementId;
    /**
     * 版本内明细序号
     */
    private Integer itemNo;
    /**
     * 功能模块名称
     */
    private String moduleName;
    /**
     * 功能名称
     */
    private String name;
    /**
     * 范围描述快照
     */
    private String description;
    /**
     * 验收标准快照
     */
    private String acceptanceCriteria;
    /**
     * 预估人天，未知为空
     */
    private BigDecimal estimatedDays;
    /**
     * 备注
     */
    private String remark;


}
