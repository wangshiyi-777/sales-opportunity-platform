package com.company.sales.module.channel.dal.dataobject.receiptallocation;

import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 到账与应收计划核销 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_receipt_allocation")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReceiptAllocationDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 已确认到账流水编号
     */
    private Long receiptId;
    /**
     * 应收计划编号
     */
    private Long receivablePlanId;
    /**
     * 本次核销金额
     */
    private BigDecimal amount;
    /**
     * 状态：active有效、reversed已冲销
     *
     */
    private String status;
    /**
     * 核销人
     */
    private Long allocatedBy;
    /**
     * 核销时间
     */
    private LocalDateTime allocatedTime;
    /**
     * 冲销人
     */
    private Long reversedBy;
    /**
     * 冲销时间
     */
    private LocalDateTime reversedTime;
    /**
     * 冲销原因
     */
    private String reversalReason;
    /**
     * 核销幂等键
     */
    private String requestKey;


}
