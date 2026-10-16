package com.company.sales.module.channel.controller.admin.quoteadvice.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 报价建议 Response VO")
@Data
public class QuoteAdviceRespVO {

    private Long opportunityId;
    private String opportunityName;

    private Long channelPartyId;
    private String channelName;

    @Schema(description = "目标商机成本价（我们报的开发成本）")
    private BigDecimal costPrice;
    @Schema(description = "目标商机约定价")
    private BigDecimal agreedPrice;

    @Schema(description = "同渠道历史平均压价幅度 =（成本价−合同价）÷成本价")
    private BigDecimal avgCutRate;
    @Schema(description = "建议报价 = 成本价 ×（1 − 平均压价幅度）")
    private BigDecimal suggestedPrice;
    @Schema(description = "建议报价区间下限（按历史最大压价幅度）")
    private BigDecimal suggestedLow;
    @Schema(description = "建议报价区间上限（按历史最小压价幅度）")
    private BigDecimal suggestedHigh;

    @Schema(description = "历史样本数")
    private Integer sampleCount;
    @Schema(description = "建议说明")
    private String notes;
}
