package com.company.sales.module.channel.controller.admin.commission.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 提成规则 新增/修改 Request VO")
@Data
public class CommissionRuleSaveReqVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "用户编号，为空即默认规则（对所有用户生效）")
    private Long userId;

    @Schema(description = "提成比例，如 0.03 表示 3%", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "提成比例不能为空")
    private BigDecimal rate;

    @Schema(description = "提成基数：receipt 回款额、contract 合同额", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "提成基数不能为空")
    private String base;

    @Schema(description = "说明")
    private String remark;
}
