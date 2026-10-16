package com.company.sales.module.channel.controller.admin.tax.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 税率口径配置 Response VO")
@Data
public class TaxConfigRespVO {

    @Schema(description = "增值税率（百分数），例如 6 表示 6%", requiredMode = Schema.RequiredMode.REQUIRED)
    private BigDecimal taxRate;

    @Schema(description = "口径说明")
    private String remark;
}
