package com.company.sales.module.channel.controller.admin.contractarchive.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 合同文件归档与核对 Response VO")
@Data
public class ContractArchiveRespVO {

    private Long id;
    private Long contractId;
    private String contractName;
    private BigDecimal contractAmount;
    private Long fileId;
    private BigDecimal recognizedAmount;
    private Boolean matched;
    private BigDecimal diff;
    private String remark;
    private String creator;
    private LocalDateTime createTime;
}
