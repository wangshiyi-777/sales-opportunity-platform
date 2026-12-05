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

    @Schema(description = "实际收款差额 = 约定价 − 合同价 − 签约时扣的通道费；未签或缺价格时为空；负数表示合同价高于约定价")
    private BigDecimal collectionGap;

    @Schema(description = "约定价最强的凭证类型：document、email、chat、minutes、verbal；为空表示没有凭证")
    private String agreedEvidenceType;
    @Schema(description = "约定价凭证的日期")
    private java.time.LocalDate agreedEvidenceDate;

    @Schema(description = "欠款起算日（合同签约日或手工登记），账龄与诉讼时效按它算；为空表示未知")
    private java.time.LocalDate debtSinceDate;

    @Schema(description = "留存利润：电信多给我们、存在我们公司的部分；原表有值用原表，否则取约定价−成本价的正数部分")
    private BigDecimal retainedProfit;
    @Schema(description = "留存利润来源：excel 原表、derived 推算")
    private String retainedOrigin;

    @Schema(description = "结算方式：bidding 招投标、cloud 云公司、selection 甄选（经季总）")
    private String settlementMethod;

    @Schema(description = "回款通道（如季总），为空表示直接回款")
    private Long collectionPartyId;
    private String collectionPartyName;

    @Schema(description = "签约时扣的通道费（合同价因此变低），不计欠款")
    private BigDecimal contractFeeAmount;

    @Schema(description = "回款时扣的通道费（实收少于应收），不计欠款")
    private BigDecimal receiptFeeAmount;

    @Schema(description = "渠道主联系人电话（本单可见范围内才会给），逾期行可直接一点拨号")
    private String contactPhone;

    @Schema(description = "已收（本方合同核销到账）")
    private BigDecimal receivedAmount;

    @Schema(description = "实际成本合计（第 33 条）")
    private BigDecimal actualCost;
    @Schema(description = "最终客户已付合计（第 46 条）")
    private BigDecimal endCustomerPaid;

    @Schema(description = "缺少的价格，如「成本价」「约定价」「合同」")
    private String missing;

    private Integer lockVersion;
}
