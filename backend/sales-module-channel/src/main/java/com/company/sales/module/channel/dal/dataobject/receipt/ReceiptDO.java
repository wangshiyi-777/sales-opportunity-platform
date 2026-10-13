package com.company.sales.module.channel.dal.dataobject.receipt;

import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 实际到账流水 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_receipt")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReceiptDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 商机编号，首期一笔到账只核销同一商机款项
     */
    private Long opportunityId;
    /**
     * 到账记录编码
     */
    private String code;
    /**
     * 录入或导入幂等键
     */
    private String requestKey;
    /**
     * 实际付款主体
     */
    private Long payerPartyId;
    /**
     * 实际到账金额
     */
    private BigDecimal amount;
    /**
     * 币种
     */
    private String currency;
    /**
     * 实际到账时间
     */
    private LocalDateTime receivedTime;
    /**
     * 银行交易参考号
     */
    private String bankReference;
    /**
     * 状态
     *
     */
    private String status;
    /**
     * 到账核验用户
     */
    private Long confirmedBy;
    /**
     * 到账核验时间
     */
    private LocalDateTime confirmedTime;
    /**
     * 到账凭证附件编号数组
     */
    private String attachmentFileIds;
    /**
     * 到账备注
     */
    private String remark;
    /**
     * 并发版本
     */
    private Integer lockVersion;


}
