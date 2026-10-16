package com.company.sales.module.channel.controller.admin.paymentterm.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 付款条款对比分桶 Response VO")
@Data
public class PaymentTermAnalysisRespVO {

    @Schema(description = "分桶键：none/one/two/multi")
    private String bucket;
    @Schema(description = "分桶名称：未排应收/一次性付清/两期分期/三期及以上")
    private String label;
    @Schema(description = "合同数")
    private Integer contractCount;
    @Schema(description = "应收计划期数合计")
    private Integer planCount;
    @Schema(description = "合同金额合计")
    private BigDecimal amount;
    @Schema(description = "平均回款天数 = avg(到账时间 − 签约日期)")
    private BigDecimal avgCollectionDays;
    @Schema(description = "平均账期天数（应收计划 payment_term_days）")
    private BigDecimal avgPaymentTermDays;
}
