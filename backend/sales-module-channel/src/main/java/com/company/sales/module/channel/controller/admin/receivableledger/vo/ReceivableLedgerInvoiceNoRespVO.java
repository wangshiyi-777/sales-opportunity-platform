package com.company.sales.module.channel.controller.admin.receivableledger.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 发票号待补（导入补登的发票，发票号为「原表未记录」）")
@Data
public class ReceivableLedgerInvoiceNoRespVO {

    private Long invoiceId;
    private Long opportunityId;
    private String opportunityName;
    private BigDecimal amount;
    private LocalDate issuedDate;
    private Integer lockVersion;
    /** 渠道名，便于对上是谁的票 */
    private String channelName;
    /** 本方合同编号，补票号时好核对 */
    private String contractCode;

}
