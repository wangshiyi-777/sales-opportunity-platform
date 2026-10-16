package com.company.sales.module.channel.controller.admin.commission.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 个人业绩 Response VO")
@Data
public class PerformanceSummaryRespVO {

    @Schema(description = "用户编号")
    private Long userId;
    @Schema(description = "用户昵称")
    private String userName;

    @Schema(description = "回款额（已确认到账合计）")
    private BigDecimal receiptAmount;
    @Schema(description = "合同额（已签本方合同有效金额合计）")
    private BigDecimal contractAmount;

    @Schema(description = "适用提成比例，未配置规则时为空")
    private BigDecimal rate;
    @Schema(description = "提成基数：receipt 回款额、contract 合同额")
    private String base;
    @Schema(description = "计提及数金额")
    private BigDecimal commissionBase;
    @Schema(description = "提成额 = 比例 × 基数，未配置规则时为空")
    private BigDecimal commissionAmount;
}
