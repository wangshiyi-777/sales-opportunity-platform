package com.company.sales.module.channel.controller.admin.contractarchive.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - 合同文件归档与核对 创建 Request VO")
@Data
public class ContractArchiveCreateReqVO {

    @Schema(description = "本方合同编号，可空")
    private Long contractId;

    @Schema(description = "盖章合同文件编号（infra_file）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "合同文件不能为空")
    private Long fileId;

    @Schema(description = "合同金额（可由看图识别预填，人工核对）")
    private BigDecimal amount;

    @Schema(description = "备注")
    private String remark;
}
