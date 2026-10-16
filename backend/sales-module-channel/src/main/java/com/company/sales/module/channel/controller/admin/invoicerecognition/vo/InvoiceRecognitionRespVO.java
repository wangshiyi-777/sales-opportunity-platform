package com.company.sales.module.channel.controller.admin.invoicerecognition.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 发票照片识别 Response VO")
@Data
public class InvoiceRecognitionRespVO {

    private Long id;
    private Long opportunityId;
    private String opportunityName;
    private Long fileId;
    private BigDecimal recognizedAmount;
    private String recognizedNo;
    private LocalDate recognizedDate;
    private String status;
    private Long confirmedInvoiceId;
    private String remark;
    private String creator;
    private LocalDateTime createTime;
}
