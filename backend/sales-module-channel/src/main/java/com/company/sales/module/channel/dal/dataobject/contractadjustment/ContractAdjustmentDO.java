package com.company.sales.module.channel.dal.dataobject.contractadjustment;

import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 合同金额调整确认记录 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_contract_adjustment")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContractAdjustmentDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 合同编号
     */
    private Long contractId;
    /**
     * 来源项目变更编号
     */
    private Long changeId;
    /**
     * 调整单编码
     */
    private String code;
    /**
     * 合同增减额，允许负数
     */
    private BigDecimal amountDelta;
    /**
     * 调整原因
     */
    private String reason;
    /**
     * 状态：draft、confirmed、void
     *
     */
    private String status;
    /**
     * 确认内部用户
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
     * 补充协议或其他确认依据
     */
    private String confirmationEvidence;
    /**
     * 调整依据附件编号数组
     */
    private String attachmentFileIds;
    /**
     * 并发版本
     */
    private Integer lockVersion;


}
