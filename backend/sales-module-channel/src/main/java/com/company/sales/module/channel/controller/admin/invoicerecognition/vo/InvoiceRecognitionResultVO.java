package com.company.sales.module.channel.controller.admin.invoicerecognition.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 发票照片识别结果 Response VO")
@Data
public class InvoiceRecognitionResultVO {

    @Schema(description = "是否有可用看图模型且识别成功")
    private Boolean recognized;

    @Schema(description = "识别不可用 / 失败时的提示（成功时为空）")
    private String message;

    @Schema(description = "发票金额（元）")
    private BigDecimal amount;

    @Schema(description = "发票号码")
    private String invoiceNo;

    @Schema(description = "开票日期")
    private LocalDate invoiceDate;

    @Schema(description = "购买方名称（仅用于人工核对展示）")
    private String buyerName;

    @Schema(description = "销售方名称（仅用于人工核对展示）")
    private String sellerName;

    @Schema(description = "实际使用的模型显示名")
    private String modelName;
}
