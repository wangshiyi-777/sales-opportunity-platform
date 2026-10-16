package com.company.sales.module.channel.controller.admin.export.vo;

import cn.idev.excel.annotation.ExcelIgnoreUnannotated;
import cn.idev.excel.annotation.ExcelProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 欠款/项目清单导出 VO")
@Data
@ExcelIgnoreUnannotated
public class DebtExportRowVO {

    @Schema(description = "项目")
    @ExcelProperty("项目")
    private String opportunityName;

    @Schema(description = "客户")
    @ExcelProperty("客户")
    private String customerName;

    @Schema(description = "渠道")
    @ExcelProperty("渠道")
    private String channelName;

    @Schema(description = "成本价")
    @ExcelProperty("成本价")
    private BigDecimal costPrice;

    @Schema(description = "约定价")
    @ExcelProperty("约定价")
    private BigDecimal agreedPrice;

    @Schema(description = "合同价")
    @ExcelProperty("合同价")
    private BigDecimal contractAmount;

    @Schema(description = "开发成本差额 = 成本价 − 约定价")
    @ExcelProperty("开发成本差额")
    private BigDecimal costGap;

    @Schema(description = "实际收款差额 = 约定价 − 合同价 − 签约时扣的通道费")
    @ExcelProperty("实际收款差额")
    private BigDecimal collectionGap;

    @Schema(description = "已收")
    @ExcelProperty("已收")
    private BigDecimal receivedAmount;

    @Schema(description = "留存利润")
    @ExcelProperty("留存利润")
    private BigDecimal retainedProfit;
}
