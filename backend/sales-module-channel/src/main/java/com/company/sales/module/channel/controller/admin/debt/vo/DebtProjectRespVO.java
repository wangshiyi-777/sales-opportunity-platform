package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 单个项目的三价与差额")
@Data
public class DebtProjectRespVO {

    private Long opportunityId;
    private String opportunityName;
    private String stage;

    @Schema(description = "主渠道（欠款按它归属），为空表示未指定")
    private Long channelPartyId;
    private String channelName;

    @Schema(description = "成本价（我们报的开发成本）")
    private BigDecimal costPrice;
    @Schema(description = "成本价来源：opportunity 商机填写 / quote 确认报价 / null 未知")
    private String costPriceSource;

    @Schema(description = "约定价（电信约定给我们的价格）")
    private BigDecimal agreedPrice;
    @Schema(description = "约定价来源：opportunity / quote / null")
    private String agreedPriceSource;

    @Schema(description = "合同价（已签本方合同有效金额合计），未签为空")
    private BigDecimal contractAmount;

    @Schema(description = "开发成本差额 = 成本价 − 约定价；缺价格时为空；负数表示约定价高于成本价")
    private BigDecimal costGap;

    @Schema(description = "实际收款差额 = 约定价 − 合同价；未签或缺价格时为空；负数表示合同价高于约定价")
    private BigDecimal collectionGap;

    @Schema(description = "已收（本方合同核销到账）")
    private BigDecimal receivedAmount;

    @Schema(description = "缺少的价格，如「成本价」「约定价」「合同」")
    private String missing;

    private Integer lockVersion;
}
