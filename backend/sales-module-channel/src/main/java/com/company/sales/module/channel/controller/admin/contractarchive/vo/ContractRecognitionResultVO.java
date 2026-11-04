package com.company.sales.module.channel.controller.admin.contractarchive.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 合同归档核对识别结果 Response VO")
@Data
public class ContractRecognitionResultVO {

    @Schema(description = "是否有可用看图模型且识别成功")
    private Boolean recognized;

    @Schema(description = "识别不可用 / 失败时的提示（成功时为空）")
    private String message;

    @Schema(description = "合同金额（元）")
    private BigDecimal amount;

    @Schema(description = "合同名称（仅用于人工核对展示）")
    private String contractName;

    @Schema(description = "签署日期（仅用于人工核对展示）")
    private LocalDate signedDate;

    @Schema(description = "甲方 / 本方名称（仅用于人工核对展示）")
    private String partyA;

    @Schema(description = "乙方 / 对方名称（仅用于人工核对展示）")
    private String partyB;

    @Schema(description = "实际使用的模型显示名")
    private String modelName;
}
