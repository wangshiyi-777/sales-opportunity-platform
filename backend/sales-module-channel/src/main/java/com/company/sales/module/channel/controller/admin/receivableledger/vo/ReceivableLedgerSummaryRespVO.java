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
    private BigDecimal deducted;
    private BigDecimal invoicedUnreceived;
    private BigDecimal overdue;

    @Schema(description = "逾期里超过 90 天仍未收的部分")
    private BigDecimal overdueOver90;

    @Schema(description = "交付中：按验收付款、项目还没验收的应收金额（签约与开票之间的那一段）")
    private BigDecimal delivering;
    @Schema(description = "交付中的项目数")
    private Integer deliveringProjects;

    @Schema(description = "各筛选的条数：all / signed_not_invoiced / invoiced_not_received / overdue / unallocated / invoice_no_missing")
    private Map<String, Integer> counts;

    @Schema(description = "逾期金额最高的前几个渠道，点一下可直接筛到该渠道催收")
    private java.util.List<ChannelOverdue> overdueByChannel;

    @Data
    public static class ChannelOverdue {
        private Long channelPartyId;
        private String channelName;
        private BigDecimal overdue;
        private Integer contractCount;
    }

}
