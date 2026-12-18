package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 电信欠款汇总")
@Data
public class DebtSummaryRespVO {

    @Schema(description = "渠道（按渠道汇总时有值；0 表示未指定渠道；整体汇总为空）")
    private Long channelPartyId;
    private String channelName;

    @Schema(description = "计入的项目数（已赢单或已签本方合同）")
    private Integer projectCount;

    @Schema(description = "开发成本差额合计（只计正数）")
    private BigDecimal costGapAmount;
    @Schema(description = "有开发成本差额的项目数")
    private Integer costGapCount;

    @Schema(description = "实际收款差额合计（只计正数）")
    private BigDecimal collectionGapAmount;
    @Schema(description = "有实际收款差额的项目数")
    private Integer collectionGapCount;

    @Schema(description = "欠款合计 = 开发成本差额 + 实际收款差额")
    private BigDecimal owedAmount;

    @Schema(description = "电信已还合计")
    private BigDecimal repaidAmount;

    @Schema(description = "其中现金还款（repay_kind=cash）")
    private BigDecimal cashRepaidAmount;
    @Schema(description = "其中项目抵债（repay_kind=offset）")
    private BigDecimal offsetRepaidAmount;

    @Schema(description = "今年已还合计（只统计当年 repaid_date，用于「今年已还」展示）")
    private BigDecimal repaidThisYearAmount;
    @Schema(description = "今年已还中的现金（repay_kind=cash）")
    private BigDecimal cashRepaidThisYearAmount;
    @Schema(description = "今年已还中的项目抵债（repay_kind=offset）")
    private BigDecimal offsetRepaidThisYearAmount;

    @Schema(description = "还欠 = 欠款合计 − 已还")
    private BigDecimal outstandingAmount;

    @Schema(description = "其中已经到期、承诺过但还没还的部分（承诺日已过、按承诺金额 − 已兑现算）；"
            + "这部分已经算在还欠里，单独列出来是为了避免被「已还」掩盖")
    private BigDecimal overduePromiseAmount;

    @Schema(description = "上述已到期没还的承诺笔数（含没写金额的「年底前处理」这类）")
    private Integer overduePromiseCount;

    @Schema(description = "负的开发成本差额合计（约定价高于成本价），单独列出不抵扣，为负数")
    private BigDecimal costGapNegativeAmount;

    @Schema(description = "负的实际收款差额合计（合同价高于约定价），单独列出不抵扣，为负数")
    private BigDecimal collectionGapNegativeAmount;

    @Schema(description = "缺价格、算不出差额的项目数")
    private Integer missingCount;
    @Schema(description = "缺价格项目的合同额合计（欠款可能少算的规模）")
    private BigDecimal missingContractAmount;

    @Schema(description = "所有已签本方合同总额")
    private BigDecimal contractAmount;
    @Schema(description = "已收")
    private BigDecimal receivedAmount;
    @Schema(description = "未收 = 合同总额 − 已收")
    private BigDecimal unreceivedAmount;

    @Schema(description = "项目留存利润合计（电信多给我们的，不抵扣欠款）")
    private BigDecimal retainedProjectAmount;
    @Schema(description = "手工补记的留存")
    private BigDecimal retainedInAmount;
    @Schema(description = "留存已支出（如商务费）")
    private BigDecimal retainedOutAmount;
    @Schema(description = "留存利润余额 = 项目留存 + 补记 − 支出")
    private BigDecimal retainedBalance;

    @Schema(description = "通道费合计（季总经手回款收取），单独留存，不计入欠款")
    private BigDecimal feeAmount;
    @Schema(description = "其中签约时扣的通道费")
    private BigDecimal contractFeeAmount;
    @Schema(description = "其中回款时扣的通道费（已从未收中扣除）")
    private BigDecimal receiptFeeAmount;
}
