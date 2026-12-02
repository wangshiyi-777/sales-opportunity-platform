package com.company.sales.module.channel.dal.dataobject.receivableplan;

import java.time.LocalDate;

import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 本方合同应收计划 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_receivable_plan")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReceivablePlanDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 本方合同编号，上游合同不得生成本方应收
     */
    private Long contractId;
    /**
     * 合同内期次编号
     */
    private Integer installmentNo;
    /**
     * 应收款项名称
     */
    private String name;
    /**
     * 预计付款主体
     */
    private Long payerPartyId;
    /**
     * 本期应收金额
     */
    private BigDecimal amount;
    /**
     * 币种
     */
    private String currency;
    /**
     * 触发依据
     *
     */
    private String triggerType;
    /**
     * 关联验收记录，非验收条件可为空
     */
    private Long acceptanceId;
    /**
     * 付款触发条件描述
     */
    private String triggerDescription;
    /**
     * 到期日，条件未触发时可为空
     */
    private LocalDate dueDate;
    /**
     * 账期天数：签约或验收触发时，到期日 = 触发日期 + 账期天数；为空按 0 天
     */
    private Integer paymentTermDays;

    private String planKind;

    private Integer warrantyDays;
    /**
     * 计划状态
     *
     */
    private String status;
    /**
     * 催收负责人
     */
    private Long ownerUserId;
    /**
     * 来源合同金额调整单
     */
    private Long adjustmentId;
    /**
     * 应收备注
     */
    private String remark;
    /**
     * 并发版本
     */
    private Integer lockVersion;


}
