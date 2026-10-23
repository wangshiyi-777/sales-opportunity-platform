package com.company.sales.module.channel.controller.admin.party.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 主体参与的商机")
@Data
public class PartyOpportunityRespVO {

    private Long opportunityId;
    private String name;
    private String stage;
    @Schema(description = "本方合同额")
    private BigDecimal contractAmount;
    @Schema(description = "还欠（成本差额 + 收款差额，负数按 0）")
    private BigDecimal owed;

}
