package com.company.sales.module.channel.controller.admin.receivableledger.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

@Schema(description = "管理后台 - 回款台账汇总")
@Data
public class ReceivableLedgerSummaryRespVO {

    private BigDecimal contractAmount;
    private BigDecimal received;
    private BigDecimal invoicedUnreceived;
    private BigDecimal overdue;

    @Schema(description = "各筛选的条数：all / signed_not_invoiced / invoiced_not_received / overdue / unallocated / invoice_no_missing")
    private Map<String, Integer> counts;

}
