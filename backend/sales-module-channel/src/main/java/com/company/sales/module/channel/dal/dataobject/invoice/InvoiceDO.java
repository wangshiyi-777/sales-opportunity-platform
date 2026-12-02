package com.company.sales.module.channel.dal.dataobject.invoice;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 开票记录 DO：按本方合同的应收计划开具，一期应收可分多张发票开具（部分开票）。
 *
 * @author 渠道经营平台
 */
@TableName("channel_invoice")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvoiceDO extends TenantBaseDO {

    @TableId
    private Long id;
    /** 商机编号（由合同带出，用于数据权限与时间线） */
    private Long opportunityId;
    /** 本方合同编号 */
    private Long contractId;
    /** 对应应收计划 */
    private Long receivablePlanId;

    private Long redOfInvoiceId;
    /** 内部开票编号 */
    private String code;
    /** 录入幂等键 */
    private String requestKey;
    /** 发票号码，开具后填写 */
    private String invoiceNo;
    /** 发票类型：normal 普票、special 专票 */
    private String invoiceType;
    /** 购方主体 */
    private Long buyerPartyId;
    /** 价税合计金额 */
    private BigDecimal amount;
    /** 税率（%），未知可空 */
    private BigDecimal taxRate;
    /** 币种 */
    private String currency;
    /** 开票日期 */
    private LocalDate issuedDate;
    /** 状态：draft 待开、issued 已开、void 作废/红冲 */
    private String status;
    /** 作废或红冲原因 */
    private String voidReason;
    /** 开票负责人 */
    private Long ownerUserId;
    /** 发票附件编号数组 */
    private String attachmentFileIds;
    /** 备注 */
    private String remark;
    /** 并发版本 */
    private Integer lockVersion;
}
