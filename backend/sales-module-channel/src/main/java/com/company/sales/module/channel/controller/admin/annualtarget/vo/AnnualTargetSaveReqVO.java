package com.company.sales.module.channel.controller.admin.annualtarget.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 年度目标 新增/修改 Request VO")
@Data
public class AnnualTargetSaveReqVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "目标年度", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "目标年度不能为空")
    private Integer year;

    @Schema(description = "用户编号，为空即全公司")
    private Long userId;

    @Schema(description = "渠道主体，为空即不限渠道")
    private Long channelPartyId;

    @Schema(description = "签约目标")
    private BigDecimal signTarget;

    @Schema(description = "回款目标")
    private BigDecimal receiptTarget;

    @Schema(description = "追欠目标")
    private BigDecimal debtTarget;
}
