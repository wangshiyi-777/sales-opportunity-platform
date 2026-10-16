package com.company.sales.module.channel.controller.admin.readonly.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 老板只读视图：四个数与欠款")
@Data
public class ReadonlySummaryRespVO {

    @Schema(description = "电信签了、还没跟我们签（赢单未签）")
    private Integer unsignedCount = 0;

    @Schema(description = "签了还没收款")
    private Integer signedNotReceivedCount = 0;

    @Schema(description = "合同总额")
    private BigDecimal contractAmount = BigDecimal.ZERO;

    @Schema(description = "已收")
    private BigDecimal receivedAmount = BigDecimal.ZERO;

    @Schema(description = "未收")
    private BigDecimal unreceivedAmount = BigDecimal.ZERO;

    @Schema(description = "电信欠我们 = 欠款 − 已还")
    private BigDecimal outstandingAmount = BigDecimal.ZERO;

    @Schema(description = "欠款合计")
    private BigDecimal owedAmount = BigDecimal.ZERO;

    @Schema(description = "电信已还")
    private BigDecimal repaidAmount = BigDecimal.ZERO;

    private Integer projectCount = 0;

    private LocalDate asOfDate;
}
