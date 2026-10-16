package com.company.sales.module.channel.controller.admin.yearsummary.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 年终总结 Response VO")
@Data
public class YearSummaryRespVO {

    @Schema(description = "年度")
    private Integer year;
    @Schema(description = "当年新签本方合同数")
    private Integer contractCount;
    @Schema(description = "当年签约金额（本方合同有效金额）")
    private BigDecimal contractAmount;
    @Schema(description = "当年回款额（已确认到账）")
    private BigDecimal receivedAmount;
    @Schema(description = "当年新增渠道数")
    private Integer newChannelCount;
    @Schema(description = "当年追回欠款额")
    private BigDecimal recoveredDebtAmount;

    @Schema(description = "风险项：赢单未签本方合同数")
    private Integer unsignedCount;
    @Schema(description = "风险项：签了未收数")
    private Integer signedNotReceivedCount;
    @Schema(description = "风险项：当前电信欠款")
    private BigDecimal outstandingAmount;

    @Schema(description = "总结正文")
    private String reportText;
}
