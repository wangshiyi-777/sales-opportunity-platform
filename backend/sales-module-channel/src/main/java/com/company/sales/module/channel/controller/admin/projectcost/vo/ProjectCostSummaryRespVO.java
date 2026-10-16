package com.company.sales.module.channel.controller.admin.projectcost.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 项目成本与毛利汇总 Response VO")
@Data
public class ProjectCostSummaryRespVO {

    private Long opportunityId;
    @Schema(description = "实际成本合计")
    private BigDecimal costAmount;
    @Schema(description = "已收合同款（无回款时用合同额）")
    private BigDecimal receivedAmount;
    @Schema(description = "合同额")
    private BigDecimal contractAmount;
    @Schema(description = "真实毛利 = 已收合同款（或合同额）− 实际成本")
    private BigDecimal grossProfit;
}
