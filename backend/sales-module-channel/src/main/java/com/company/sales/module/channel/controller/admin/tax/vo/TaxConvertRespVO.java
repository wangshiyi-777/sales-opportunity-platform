package com.company.sales.module.channel.controller.admin.tax.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 含税/不含税换算 Response VO")
@Data
public class TaxConvertRespVO {

    @Schema(description = "换算方向：incl 输入含税价、excl 输入不含税价", requiredMode = Schema.RequiredMode.REQUIRED)
    private String mode;

    @Schema(description = "使用的增值税率（百分数），例如 6 表示 6%", requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal taxRate;

    @Schema(description = "输入金额")
    private BigDecimal amount;

    @Schema(description = "不含税金额")
    private BigDecimal exclusiveAmount;

    @Schema(description = "含税金额")
    private BigDecimal inclusiveAmount;

    @Schema(description = "税额")
    private BigDecimal taxAmount;
}
