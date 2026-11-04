package com.company.sales.module.channel.controller.admin.invoicerecognition.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 发票照片识别 确认 Request VO")
@Data
public class InvoiceRecognitionConfirmReqVO {

    @Schema(description = "识别记录编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "识别记录编号不能为空")
    private Long id;

    @Schema(description = "发票金额（可由看图识别预填，人工核对）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "发票金额不能为空")
    private BigDecimal amount;

    @Schema(description = "发票号码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "发票号码不能为空")
    private String invoiceNo;

    @Schema(description = "开票日期", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "开票日期不能为空")
    private LocalDate invoiceDate;

    @Schema(description = "商机编号，可空（识别记录已带出时可省略）")
    private Long opportunityId;
}
