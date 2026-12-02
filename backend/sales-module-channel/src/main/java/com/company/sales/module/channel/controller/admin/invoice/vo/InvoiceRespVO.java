package com.company.sales.module.channel.controller.admin.invoice.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 开票记录 Response VO")
@Data
public class InvoiceRespVO {
    private Long id;
    private Long opportunityId;
    private Long contractId;
    private Long receivablePlanId;

    private Long redOfInvoiceId;
    private String code;
    private String requestKey;
    private String invoiceNo;
    private String invoiceType;
    private Long buyerPartyId;
    private BigDecimal amount;
    private BigDecimal taxRate;
    private String currency;
    private LocalDate issuedDate;
    private String status;
    private String voidReason;
    private Long ownerUserId;
    private String attachmentFileIds;
    private String remark;
    private Integer lockVersion;
    private LocalDateTime createTime;
}
