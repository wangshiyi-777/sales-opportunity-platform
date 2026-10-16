package com.company.sales.module.channel.controller.admin.tax.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 税率口径配置保存 Request VO")
@Data
public class TaxConfigSaveReqVO {

    @Schema(description = "增值税率（百分数），例如 6 表示 6%", requiredMode = Schema.RequiredMode.REQUIRED, example = "6")
    @NotNull(message = "税率不能为空")
    @DecimalMin(value = "0", message = "税率不能小于 0")
    @DecimalMax(value = "100", message = "税率不能大于 100")
    private BigDecimal taxRate;

    @Schema(description = "口径说明")
    private String remark;
}
