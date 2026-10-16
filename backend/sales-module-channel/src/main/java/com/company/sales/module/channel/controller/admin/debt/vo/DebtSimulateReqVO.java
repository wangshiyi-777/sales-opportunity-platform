package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 接单影响预估 Request VO")
@Data
public class DebtSimulateReqVO {

    @Schema(description = "渠道主体，可空（为空看总额）")
    private Long channelPartyId;

    @Schema(description = "编辑商机时传入，排除本商机现有欠款")
    private Long opportunityId;

    @Schema(description = "成本价")
    private BigDecimal costPrice;

    @Schema(description = "约定价")
    private BigDecimal agreedPrice;

    @Schema(description = "预计合同价")
    private BigDecimal expectedContractAmount;
}
