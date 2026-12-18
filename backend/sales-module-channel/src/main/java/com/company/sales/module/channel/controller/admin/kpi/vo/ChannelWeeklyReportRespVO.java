package com.company.sales.module.channel.controller.admin.kpi.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 老板周报 Response VO")
@Data
public class ChannelWeeklyReportRespVO {

    @Schema(description = "周起始日（周一）")
    private LocalDate statWeek;

    @Schema(description = "合同总额")
    private BigDecimal contractAmount;
    @Schema(description = "已收")
    private BigDecimal receivedAmount;
    @Schema(description = "未收")
    private BigDecimal unreceivedAmount;
    @Schema(description = "电信欠我们")
    private BigDecimal outstandingAmount;
    @Schema(description = "电信签了但未跟我们签")
    private Integer unsignedCount;
    @Schema(description = "签了还没收款")
    private Integer signedNotReceivedCount;

    @Schema(description = "本周回款")
    private BigDecimal weekReceiptAmount;
    @Schema(description = "本周电信还款")
    private BigDecimal weekRepaymentAmount;
    @Schema(description = "本周新签本方合同数")
    private Integer weekNewContractCount;
    @Schema(description = "本周新签本方合同金额（按签约日归周，与「本周新签数」同口径；F-31 给移动端「本周签约」用）")
    private BigDecimal weekSignAmount;

    @Schema(description = "较上周：还欠变化")
    private BigDecimal outstandingDelta;
    @Schema(description = "较上周：未收变化")
    private BigDecimal unreceivedDelta;

    @Schema(description = "风险前三")
    private String riskSummary;
    @Schema(description = "周报正文")
    private String reportText;
}
