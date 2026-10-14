package com.company.sales.module.channel.controller.admin.opportunity.vo;

import com.company.sales.module.channel.controller.admin.common.vo.ChannelAmountSummaryVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 商机金额概览（统一口径）")
@Data
@EqualsAndHashCode(callSuper = true)
public class OpportunityAmountRespVO extends ChannelAmountSummaryVO {

    @Schema(description = "客户预算")
    private BigDecimal customerBudget;

    @Schema(description = "中标/客户合同金额（商机登记值）")
    private BigDecimal awardedAmount;

    @Schema(description = "当前确认报价版本号，未确认时为空")
    private Integer confirmedQuoteVersionNo;

    @Schema(description = "确认报价：我方成本（任一明细未知则为空）")
    private BigDecimal quoteOurCostAmount;

    @Schema(description = "确认报价：给渠道结算价")
    private BigDecimal quoteChannelSettlementAmount;

    @Schema(description = "确认报价：渠道对外价")
    private BigDecimal quoteChannelExternalAmount;

}
