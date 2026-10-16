package com.company.sales.module.channel.controller.admin.budgetrhythm.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 客户预算节奏月度桶 Response VO")
@Data
public class BudgetRhythmRespVO {

    @Schema(description = "月份 1-12")
    private Integer month;
    @Schema(description = "该月赢单签约数")
    private Integer signCount;
    @Schema(description = "该月签约金额（约定价，缺失取客户预算）")
    private BigDecimal signAmount;
    @Schema(description = "该月最终客户付款笔数")
    private Integer paymentCount;
    @Schema(description = "该月最终客户付款金额")
    private BigDecimal paymentAmount;
}
