package com.company.sales.module.channel.controller.admin.invoice.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - 登记已开具发票 Request VO")
@Data
public class InvoiceIssueReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "编号不能为空")
    private Long id;

    @Schema(description = "并发版本", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "并发版本不能为空")
    private Integer lockVersion;

    @Schema(description = "发票号码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "发票号码不能为空")
    @Size(max = 64, message = "发票号码长度超限")
    private String invoiceNo;

    @Schema(description = "开票日期", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "开票日期不能为空")
    private LocalDate issuedDate;

    @Schema(description = "发票附件编号数组 JSON")
    private String attachmentFileIds;
}
