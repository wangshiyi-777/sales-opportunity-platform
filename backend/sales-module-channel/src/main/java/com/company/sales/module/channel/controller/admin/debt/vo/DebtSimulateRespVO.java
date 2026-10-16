package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Schema(description = "管理后台 - 接单影响预估 Response VO")
@Data
public class DebtSimulateRespVO {

    @Schema(description = "本项目开发成本差额 = 成本价 − 约定价")
    private BigDecimal costGap;
    @Schema(description = "本项目实际收款差额 = 约定价 − 预计合同价")
    private BigDecimal collectionGap;
    @Schema(description = "本项目计入欠款的差额（正数部分）")
    private BigDecimal projectGap;

    @Schema(description = "该渠道当前欠款")
    private BigDecimal currentDebt;
    @Schema(description = "接单后该渠道欠款")
    private BigDecimal afterDebt;

    @Schema(description = "该渠道历史平均压价幅度 =（成本价−合同价）÷成本价")
    private BigDecimal avgPriceCutRate;
    @Schema(description = "该渠道历史平均回款周期（天），暂无数据时为空")
    private Integer avgCollectionDays;
    @Schema(description = "按历史压价推算的预计实际合同价")
    private BigDecimal suggestedContractAmount;

    @Schema(description = "触线提示（合作底线规则，只提示不拦截）")
    private List<String> warnings;
}
