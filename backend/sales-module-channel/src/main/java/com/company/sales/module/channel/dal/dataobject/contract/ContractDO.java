package com.company.sales.module.channel.dal.dataobject.contract;

import java.time.LocalDate;

import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 上游与本方合同 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_contract")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContractDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 商机编号
     */
    private Long opportunityId;
    /**
     * 内部合同编码
     */
    private String code;
    /**
     * 对方合同编号
     */
    private String externalNo;
    /**
     * 合同名称
     */
    private String name;
    /**
     * 类型
     *
     */
    private String kind;
    /**
     * 对应已确认报价版本
     */
    private Long quoteVersionId;
    /**
     * 金额汇总归属渠道，直客为空
     */
    private Long settlementChannelPartyId;
    /**
     * 合同负责人
     */
    private Long ownerUserId;
    /**
     * 状态
     *
     */
    private String status;
    /**
     * 基础合同总额；本方为应收依据，上游仅为参考
     */
    private BigDecimal amount;
    /**
     * 币种
     */
    private String currency;
    /**
     * 预期签署截止日期
     */
    private LocalDate signDueDate;
    /**
     * 实际签署日期
     */
    private LocalDate signedDate;
    /**
     * 生效日期
     */
    private LocalDate effectiveDate;
    /**
     * 约定到期日期
     */
    private LocalDate endDate;
    /**
     * 是否按年（年费/续签合同）：到期前提醒续签和开票
     */
    private Boolean annual;
    /**
     * 年费金额（按年合同）
     */
    private BigDecimal annualAmount;
    /**
     * 合同及签署附件编号数组
     */
    private String attachmentFileIds;
    /**
     * 合同备注
     */
    private String remark;
    /**
     * 并发版本
     */
    private Integer lockVersion;


    private java.math.BigDecimal defaultTaxRate;
    private String defaultInvoiceType;
    private java.math.BigDecimal warrantyRatio;
    private Integer warrantyMonths;
}
