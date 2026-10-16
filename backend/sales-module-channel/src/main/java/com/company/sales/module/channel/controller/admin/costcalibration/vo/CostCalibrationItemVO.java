package com.company.sales.module.channel.controller.admin.costcalibration.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 成本价校准单项")
@Data
public class CostCalibrationItemVO {

    private Long opportunityId;
    private String opportunityName;

    @Schema(description = "报价成本价（商机填写优先，未填取最新确认报价我方成本）")
    private BigDecimal quotedCost;
    @Schema(description = "报价成本价来源：opportunity 商机填写 / quote 确认报价 / null 未知")
    private String quotedCostSource;
    @Schema(description = "实际成本合计")
    private BigDecimal actualCost;
    @Schema(description = "偏差 = 实际成本 − 报价成本")
    private BigDecimal deviation;
    @Schema(description = "偏差率 = 偏差 ÷ 报价成本")
    private BigDecimal deviationRate;
}
