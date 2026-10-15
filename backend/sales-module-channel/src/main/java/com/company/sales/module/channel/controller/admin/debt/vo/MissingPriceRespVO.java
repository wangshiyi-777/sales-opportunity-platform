package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 缺价格的项目（欠款可能少算）")
@Data
public class MissingPriceRespVO {
    private Long opportunityId;
    private String opportunityName;
    private String stage;
    private Long channelPartyId;
    private String channelName;
    private Integer lockVersion;

    @Schema(description = "商机上填写的成本价（不含报价回退）")
    private BigDecimal costPrice;
    @Schema(description = "商机上填写的约定价（不含报价回退）")
    private BigDecimal agreedPrice;
    @Schema(description = "确认报价里的我方成本，可作参考")
    private BigDecimal quoteCost;
    @Schema(description = "确认报价里的给渠道结算价，可作参考")
    private BigDecimal quoteAgreed;
    @Schema(description = "合同价（已签本方合同）")
    private BigDecimal contractAmount;

    @Schema(description = "缺成本价：开发成本差额算不了")
    private Boolean missingCost;
    @Schema(description = "缺约定价：两项差额都算不了")
    private Boolean missingAgreed;
    @Schema(description = "已签本方合同但合同额为 0")
    private Boolean contractAbnormal;

    @Schema(description = "已标记不计欠款")
    private Boolean exempt;
    private String exemptReason;
}
