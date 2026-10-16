package com.company.sales.module.channel.controller.admin.handover.vo;

import cn.idev.excel.annotation.ExcelIgnoreUnannotated;
import cn.idev.excel.annotation.ExcelProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 交接包现状")
@Data
@ExcelIgnoreUnannotated
public class HandoverStatusVO {

    @Schema(description = "渠道")
    @ExcelProperty("渠道")
    private String channelName;

    @Schema(description = "统计日期")
    @ExcelProperty("统计日期")
    private LocalDate asOfDate;

    @Schema(description = "项目数")
    @ExcelProperty("项目数")
    private Integer projectCount;

    @Schema(description = "合同额")
    @ExcelProperty("合同额")
    private BigDecimal contractAmount;

    @Schema(description = "已收")
    @ExcelProperty("已收")
    private BigDecimal receivedAmount;

    @Schema(description = "未收")
    @ExcelProperty("未收")
    private BigDecimal unreceivedAmount;

    @Schema(description = "开发成本差额")
    @ExcelProperty("开发成本差额")
    private BigDecimal costGapAmount;

    @Schema(description = "实际收款差额")
    @ExcelProperty("实际收款差额")
    private BigDecimal collectionGapAmount;

    @Schema(description = "欠款合计")
    @ExcelProperty("欠款合计")
    private BigDecimal owedAmount;

    @Schema(description = "已还")
    @ExcelProperty("已还")
    private BigDecimal repaidAmount;

    @Schema(description = "尚欠")
    @ExcelProperty("尚欠")
    private BigDecimal outstandingAmount;

    @Schema(description = "未兑现承诺数")
    @ExcelProperty("未兑现承诺数")
    private Integer openPromiseCount;
}
