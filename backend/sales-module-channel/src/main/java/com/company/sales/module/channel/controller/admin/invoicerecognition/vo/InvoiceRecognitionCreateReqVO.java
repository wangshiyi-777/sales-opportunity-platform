package com.company.sales.module.channel.controller.admin.invoicerecognition.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - 发票照片识别 创建 Request VO")
@Data
public class InvoiceRecognitionCreateReqVO {

    @Schema(description = "发票照片文件编号（infra_file）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "发票照片不能为空")
    private Long fileId;

    @Schema(description = "商机编号，可空")
    private Long opportunityId;

    @Schema(description = "备注")
    private String remark;
}
