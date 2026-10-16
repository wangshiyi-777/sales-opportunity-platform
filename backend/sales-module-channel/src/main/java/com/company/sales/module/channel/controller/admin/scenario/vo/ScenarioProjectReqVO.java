package com.company.sales.module.channel.controller.admin.scenario.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 情景推演单项目 Request VO")
@Data
public class ScenarioProjectReqVO {

    @Schema(description = "渠道主体，为空按未指定渠道处理")
    private Long channelPartyId;

    @Schema(description = "成本价")
    private BigDecimal costPrice;

    @Schema(description = "约定价")
    private BigDecimal agreedPrice;

    @Schema(description = "预计合同价")
    private BigDecimal expectedContractAmount;

    @Schema(description = "编辑已有项目时传入，排除该项目现有欠款")
    private Long opportunityId;
}
